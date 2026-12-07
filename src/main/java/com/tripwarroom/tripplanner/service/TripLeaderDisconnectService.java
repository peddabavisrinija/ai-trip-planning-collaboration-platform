package com.tripwarroom.tripplanner.service;

import com.tripwarroom.tripplanner.entity.Trip;
import com.tripwarroom.tripplanner.entity.TripMember;
import com.tripwarroom.tripplanner.repository.TripMemberRepository;
import com.tripwarroom.tripplanner.repository.TripRepository;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Comparator;
import java.util.List;
import java.util.Map;

@Service
public class TripLeaderDisconnectService {

    private final TripRepository tripRepository;
    private final TripMemberRepository memberRepository;
    private final TripRealtimeHub realtimeHub;
    private final TripRealtimeEventPublisher eventPublisher;

    public TripLeaderDisconnectService(
            TripRepository tripRepository,
            TripMemberRepository memberRepository,
            TripRealtimeHub realtimeHub,
            TripRealtimeEventPublisher eventPublisher) {
        this.tripRepository = tripRepository;
        this.memberRepository = memberRepository;
        this.realtimeHub = realtimeHub;
        this.eventPublisher = eventPublisher;
    }

    @Transactional
    public Map<String, Object> transferAfterLeaderDisconnect(
            Long tripId, Long disconnectedLeaderId, String leaderEmail) {

        if (tripId == null || disconnectedLeaderId == null
                || leaderEmail == null || leaderEmail.isBlank()) {
            throw new IllegalArgumentException(
                    "Trip and disconnected Leader details are required");
        }

        Trip trip = tripRepository.findByIdForUpdate(tripId)
                .orElseThrow(() ->
                        new IllegalArgumentException("Trip not found"));

        if (trip.getLeader() == null
                || !trip.getLeader().getId().equals(disconnectedLeaderId)) {
            return Map.of(
                    "transferred", false,
                    "reason", "Leadership has already changed");
        }

        if (realtimeHub.isParticipantConnected(tripId, leaderEmail)) {
            return Map.of(
                    "transferred", false,
                    "reason", "Leader reconnected");
        }

        List<TripMember> candidates = memberRepository.findByTripId(tripId)
                .stream()
                .filter(member ->
                        member.getRole() == TripMember.Role.PLANNER)
                .filter(TripMember::isAttending)
                .filter(member -> !member.isMuted())
                .filter(member -> realtimeHub.isParticipantConnected(
                        tripId, member.getUser().getEmail()))
                .sorted(Comparator
                        .comparing(TripMember::getJoinedAt)
                        .thenComparing(TripMember::getId))
                .toList();

        if (candidates.isEmpty()) {
            return Map.of(
                    "transferred", false,
                    "reason",
                    "No eligible connected Planner; existing Leader retained");
        }

        TripMember newLeader = candidates.get(0);

        TripMember previousLeader = memberRepository
                .findByTripIdAndUserId(tripId, disconnectedLeaderId)
                .orElseThrow(() ->
                        new IllegalStateException(
                                "Current Leader membership missing"));

        previousLeader.setRole(TripMember.Role.PLANNER);
        newLeader.setRole(TripMember.Role.LEADER);
        trip.setLeader(newLeader.getUser());

        memberRepository.saveAndFlush(previousLeader);
        memberRepository.saveAndFlush(newLeader);
        tripRepository.saveAndFlush(trip);

        eventPublisher.publishAfterCommit(
                tripId,
                "trip.leader.transferred",
                Map.of(
                        "previousLeaderUserId", disconnectedLeaderId,
                        "newLeaderUserId", newLeader.getUser().getId(),
                        "changedBy", "automatic_disconnect_handover"));

        return Map.of(
                "transferred", true,
                "previousLeaderUserId", disconnectedLeaderId,
                "newLeaderUserId", newLeader.getUser().getId(),
                "message",
                "Leadership transferred after Leader disconnect");
    }
}