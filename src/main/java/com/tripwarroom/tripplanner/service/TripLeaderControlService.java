package com.tripwarroom.tripplanner.service;

import com.tripwarroom.tripplanner.entity.Trip;
import com.tripwarroom.tripplanner.entity.TripMember;
import com.tripwarroom.tripplanner.repository.TripMemberRepository;
import com.tripwarroom.tripplanner.repository.TripRepository;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Map;

@Service
public class TripLeaderControlService {

    private final TripMemberRepository memberRepository;
    private final TripRepository tripRepository;
    private final TripAuthorizationService authorizationService;
    private final TripRealtimeEventPublisher eventPublisher;

    public TripLeaderControlService(
            TripMemberRepository memberRepository,
            TripRepository tripRepository,
            TripAuthorizationService authorizationService,
            TripRealtimeEventPublisher eventPublisher) {
        this.memberRepository = memberRepository;
        this.tripRepository = tripRepository;
        this.authorizationService = authorizationService;
        this.eventPublisher = eventPublisher;
    }

    @Transactional
    public Map<String, Object> setMuted(
            Long tripId, Long targetUserId,
            String leaderEmail, boolean muted) {

        if (tripId == null || targetUserId == null
                || leaderEmail == null || leaderEmail.isBlank()) {
            throw new IllegalArgumentException(
                    "Trip, participant and Leader details are required");
        }

        TripMember leader =
                authorizationService.requireMembership(tripId, leaderEmail);
        authorizationService.requireLeader(leader);

        TripMember target = memberRepository
                .findByTripIdAndUserId(tripId, targetUserId)
                .orElseThrow(() -> new IllegalArgumentException(
                        "Participant is not a member of this trip"));

        if (target.getRole() == TripMember.Role.LEADER
                || target.getRole() == TripMember.Role.ADMIN) {
            throw new IllegalArgumentException(
                    "The Leader or an ADMIN cannot be muted through this control");
        }

        target.setMuted(muted);
        memberRepository.saveAndFlush(target);

        eventPublisher.publishAfterCommit(
                tripId,
                "trip.member.mute.updated",
                Map.of("userId", targetUserId,
                        "muted", muted,
                        "changedBy", leaderEmail));

        return Map.of(
                "tripId", tripId,
                "userId", targetUserId,
                "muted", muted,
                "message", muted
                        ? "Participant muted successfully"
                        : "Participant unmuted successfully");
    }

    @Transactional
    public Map<String, Object> removeParticipant(
            Long tripId, Long targetUserId, String leaderEmail) {

        validateControlRequest(tripId, targetUserId, leaderEmail);

        Trip trip = tripRepository.findByIdForUpdate(tripId)
                .orElseThrow(() ->
                        new IllegalArgumentException("Trip not found"));

        TripMember leader =
                authorizationService.requireMembership(tripId, leaderEmail);
        authorizationService.requireLeader(leader);
        verifyCurrentLeader(trip, leader);

        TripMember target = memberRepository
                .findByTripIdAndUserId(tripId, targetUserId)
                .orElseThrow(() -> new IllegalArgumentException(
                        "Participant is not a member of this trip"));

        if (target.getRole() == TripMember.Role.LEADER
                || target.getRole() == TripMember.Role.ADMIN
                || targetUserId.equals(trip.getLeader().getId())) {
            throw new IllegalArgumentException(
                    "The Leader or an ADMIN cannot be removed through this control");
        }

        String removedRole = target.getRole().name();
        memberRepository.delete(target);
        memberRepository.flush();

        eventPublisher.publishAfterCommit(
                tripId,
                "trip.member.removed",
                Map.of(
                        "userId", targetUserId,
                        "removedRole", removedRole,
                        "removedBy", leaderEmail));

        return Map.of(
                "tripId", tripId,
                "userId", targetUserId,
                "removed", true,
                "message", "Participant removed successfully");
    }

    @Transactional
    public Map<String, Object> transferLeadership(
            Long tripId, Long targetUserId, String leaderEmail) {

        validateControlRequest(tripId, targetUserId, leaderEmail);

        Trip trip = tripRepository.findByIdForUpdate(tripId)
                .orElseThrow(() ->
                        new IllegalArgumentException("Trip not found"));

        TripMember currentLeader =
                authorizationService.requireMembership(tripId, leaderEmail);
        authorizationService.requireLeader(currentLeader);
        verifyCurrentLeader(trip, currentLeader);

        if (currentLeader.getUser().getId().equals(targetUserId)) {
            throw new IllegalArgumentException(
                    "You are already the Leader of this trip");
        }

        TripMember newLeader = memberRepository
                .findByTripIdAndUserId(tripId, targetUserId)
                .orElseThrow(() -> new IllegalArgumentException(
                        "New Leader must already be a member of this trip"));

        if (newLeader.getRole() == TripMember.Role.LEADER
                || newLeader.getRole() == TripMember.Role.ADMIN) {
            throw new IllegalArgumentException(
                    "Select an eligible Planner or Viewer as the new Leader");
        }

        Long previousLeaderId = currentLeader.getUser().getId();

        currentLeader.setRole(TripMember.Role.PLANNER);
        newLeader.setRole(TripMember.Role.LEADER);
        trip.setLeader(newLeader.getUser());

        memberRepository.saveAndFlush(currentLeader);
        memberRepository.saveAndFlush(newLeader);
        tripRepository.saveAndFlush(trip);

        eventPublisher.publishAfterCommit(
                tripId,
                "trip.leader.transferred",
                Map.of(
                        "previousLeaderUserId", previousLeaderId,
                        "newLeaderUserId", targetUserId,
                        "changedBy", leaderEmail));

        return Map.of(
                "tripId", tripId,
                "previousLeaderUserId", previousLeaderId,
                "newLeaderUserId", targetUserId,
                "message", "Trip leadership transferred successfully");
    }

    private void verifyCurrentLeader(Trip trip, TripMember membership) {
        if (trip.getLeader() == null
                || !trip.getLeader().getId().equals(
                        membership.getUser().getId())) {
            throw new IllegalStateException(
                    "Trip Leader record and membership role do not match");
        }
    }

    private void validateControlRequest(
            Long tripId, Long targetUserId, String leaderEmail) {
        if (tripId == null || targetUserId == null
                || leaderEmail == null || leaderEmail.isBlank()) {
            throw new IllegalArgumentException(
                    "Trip, participant and Leader details are required");
        }
    }
}