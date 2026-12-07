
package com.tripwarroom.tripplanner.service;

import com.tripwarroom.tripplanner.entity.Trip;
import com.tripwarroom.tripplanner.entity.TripMember;
import com.tripwarroom.tripplanner.entity.User;

import com.tripwarroom.tripplanner.repository.TripRepository;
import com.tripwarroom.tripplanner.repository.TripMemberRepository;
import com.tripwarroom.tripplanner.repository.UserRepository;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.security.SecureRandom;
import java.time.LocalDate;

@Service
public class TripService {

    private final TripRepository tripRepository;
    private final TripMemberRepository tripMemberRepository;
    private final UserRepository userRepository;

    private final SecureRandom random = new SecureRandom();

    private static final String CHARACTERS =
            "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";

    public TripService(
            TripRepository tripRepository,
            TripMemberRepository tripMemberRepository,
            UserRepository userRepository) {

        this.tripRepository = tripRepository;
        this.tripMemberRepository = tripMemberRepository;
        this.userRepository = userRepository;
    }

    @Transactional
    public Trip createTrip(
            String leaderEmail,
            String destination,
            LocalDate startDate,
            LocalDate endDate,
            BigDecimal totalBudget,
            Integer maxParticipants) {

        // Find the user creating the trip.
        User leader = userRepository.findByEmail(leaderEmail)
                .orElseThrow(() ->
                        new IllegalArgumentException("User not found"));

        // Validate trip dates.
        if (startDate == null || endDate == null ||
                !endDate.isAfter(startDate)) {
            throw new IllegalArgumentException(
                    "End date must be after start date");
        }

        // Validate budget and participant count.
        if (totalBudget == null ||
                totalBudget.compareTo(BigDecimal.ZERO) <= 0) {
            throw new IllegalArgumentException(
                    "Budget must be greater than zero");
        }

        if (maxParticipants == null || maxParticipants < 1) {
            throw new IllegalArgumentException(
                    "At least one participant is required");
        }

        // Create a new Trip object.
        Trip trip = new Trip();

        trip.setLeader(leader);
        trip.setDestination(destination);
        trip.setStartDate(startDate);
        trip.setEndDate(endDate);
        trip.setTotalBudget(totalBudget);
        trip.setMaxParticipants(maxParticipants);
        trip.setStatus(Trip.Status.DRAFTING);
        trip.setInviteCode(generateUniqueInviteCode());

        // Save the trip first to generate its database ID.
        Trip savedTrip = tripRepository.save(trip);

        // Automatically register the creator as the trip LEADER.
        TripMember leaderMembership = new TripMember();

        leaderMembership.setTrip(savedTrip);
        leaderMembership.setUser(leader);
        leaderMembership.setRole(TripMember.Role.LEADER);

        tripMemberRepository.save(leaderMembership);

        return savedTrip;
    }

@Transactional
public TripMember joinTrip(String userEmail, String inviteCode) {

    // Find the user who wants to join.
    User user = userRepository.findByEmail(userEmail)
            .orElseThrow(() ->
                    new IllegalArgumentException("User not found"));

    // Find the trip using its invitation code.
   Trip trip = tripRepository.findByInviteCodeForUpdate(inviteCode)
        .orElseThrow(() ->
                new IllegalArgumentException("Invalid invite code"));
    // Check whether this user is already a member.
    if (tripMemberRepository.existsByTripIdAndUserId(
            trip.getId(), user.getId())) {

        throw new IllegalArgumentException(
                "You are already a member of this trip");
    }

    // Check whether the trip has reached its participant limit.
    if (tripMemberRepository.countByTripId(trip.getId())
            >= trip.getMaxParticipants()) {

        throw new IllegalArgumentException(
                "This trip has reached its participant limit");
    }

    // Add the user as a PLANNER.
    TripMember member = new TripMember();

    member.setTrip(trip);
    member.setUser(user);
    member.setRole(TripMember.Role.PLANNER);

    return tripMemberRepository.save(member);
}

    private String generateUniqueInviteCode() {

        String inviteCode;

        do {
            inviteCode = "AB-" + generateRandomCharacters(4);
        } while (tripRepository.existsByInviteCode(inviteCode));

        return inviteCode;
    }

    private String generateRandomCharacters(int length) {

        StringBuilder code = new StringBuilder();

        for (int i = 0; i < length; i++) {
            int index = random.nextInt(CHARACTERS.length());
            code.append(CHARACTERS.charAt(index));
        }

        return code.toString();
    }
}
