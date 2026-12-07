package com.tripwarroom.tripplanner.service;

import com.tripwarroom.tripplanner.entity.Trip;
import com.tripwarroom.tripplanner.entity.TripMember;
import com.tripwarroom.tripplanner.entity.User;
import com.tripwarroom.tripplanner.repository.TripMemberRepository;
import com.tripwarroom.tripplanner.repository.TripRepository;
import com.tripwarroom.tripplanner.repository.UserRepository;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.security.access.AccessDeniedException;

import java.util.Arrays;

@Service
public class TripAuthorizationService {

    private final TripMemberRepository tripMemberRepository;
    private final UserRepository userRepository;
    private final TripRepository tripRepository;

    public TripAuthorizationService(
            TripMemberRepository tripMemberRepository,
            UserRepository userRepository) {
        this.tripMemberRepository = tripMemberRepository;
        this.userRepository = userRepository;
        this.tripRepository = null;
    }

    @Autowired
    public TripAuthorizationService(
            TripMemberRepository tripMemberRepository,
            UserRepository userRepository,
            TripRepository tripRepository) {
        this.tripMemberRepository = tripMemberRepository;
        this.userRepository = userRepository;
        this.tripRepository = tripRepository;
    }

    public TripMember requireMembership(Long tripId, String userEmail) {
        if (tripId == null || userEmail == null || userEmail.isBlank()) {
            throw new IllegalArgumentException(
                    "Trip ID and authenticated user are required");
        }

        User user = userRepository.findByEmail(userEmail)
                .orElseThrow(() -> new IllegalArgumentException("User not found"));

        return tripMemberRepository.findByTripIdAndUserId(tripId, user.getId())
                .orElseThrow(() -> new IllegalArgumentException(
                        "You are not a member of this trip"));
    }

    public void requireRoomOpen(Trip trip, TripMember member) {
        if (trip == null || member == null) {
            throw new IllegalArgumentException("Trip and membership are required");
        }

        if (member.getRole() == TripMember.Role.LEADER) {
            return;
        }

        if (trip.isRoomLocked()) {
            throw new AccessDeniedException(
                    "This trip room is locked by its Leader");
        }
    }

    public void requireRoomOpen(Long tripId, TripMember member) {
        if (member == null) {
            throw new IllegalArgumentException("Trip membership is required");
        }

        if (member.getRole() == TripMember.Role.LEADER) {
            return;
        }

        if (tripRepository == null) {
            throw new IllegalStateException("Trip repository is unavailable");
        }

        Trip trip = tripRepository.findById(tripId)
                .orElseThrow(() -> new IllegalArgumentException("Trip not found"));

        requireRoomOpen(trip, member);
    }

    public TripMember requireUnmutedMembership(Long tripId, String userEmail) {
        TripMember member = requireMembership(tripId, userEmail);

        if (member.isMuted()) {
            throw new AccessDeniedException(
                    "You are muted and cannot send chat interactions");
        }

        requireRoomOpen(tripId, member);
        return member;
    }

    public TripMember requireAnyRole(
            Long tripId, String userEmail, TripMember.Role... allowedRoles) {
        TripMember member = requireMembership(tripId, userEmail);
        requireAnyRole(member, allowedRoles);
        return member;
    }

    public void requireAnyRole(
            TripMember member, TripMember.Role... allowedRoles) {
        if (member == null || member.getRole() == null) {
            throw new IllegalArgumentException(
                    "Trip membership and role are required");
        }

        if (allowedRoles == null || allowedRoles.length == 0) {
            throw new IllegalArgumentException(
                    "At least one permitted role must be specified");
        }

        boolean permitted = Arrays.stream(allowedRoles)
                .anyMatch(role -> role == member.getRole());

        if (!permitted) {
            throw new AccessDeniedException(
                    "You do not have permission to perform this action");
        }
    }

    public void requireLeader(TripMember member) {
        requireAnyRole(member, TripMember.Role.LEADER);
    }
}