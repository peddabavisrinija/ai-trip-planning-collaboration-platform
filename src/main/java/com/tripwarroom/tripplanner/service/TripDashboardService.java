package com.tripwarroom.tripplanner.service;

import com.tripwarroom.tripplanner.dto.PastTripResponse;
import com.tripwarroom.tripplanner.dto.CurrentTripResponse;
import com.tripwarroom.tripplanner.entity.Trip;
import com.tripwarroom.tripplanner.entity.TripMember;
import com.tripwarroom.tripplanner.entity.User;
import com.tripwarroom.tripplanner.repository.TripMemberRepository;
import com.tripwarroom.tripplanner.repository.UserRepository;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.Comparator;
import java.util.List;

@Service
public class TripDashboardService {

    private final TripMemberRepository tripMemberRepository;
    private final UserRepository userRepository;

    public TripDashboardService(
            TripMemberRepository tripMemberRepository,
            UserRepository userRepository) {
        this.tripMemberRepository = tripMemberRepository;
        this.userRepository = userRepository;
    }

    @Transactional(readOnly = true)
    public List<PastTripResponse> getPastTrips(String email) {

        User user = userRepository.findByEmail(email)
                .orElseThrow(() ->
                        new IllegalArgumentException("User not found"));

        LocalDate today = LocalDate.now();

        return tripMemberRepository.findByUserId(user.getId())
                .stream()
                .filter(member -> {
                    Trip trip = member.getTrip();

                    return trip.getStatus() == Trip.Status.FINALIZED
                            || (trip.getEndDate() != null
                            && trip.getEndDate().isBefore(today));
                })
                .sorted(Comparator.comparing(
                        (TripMember member) ->
                                member.getTrip().getEndDate(),
                        Comparator.nullsLast(Comparator.reverseOrder())
                ))
                .map(member -> {
                    Trip trip = member.getTrip();

                    return new PastTripResponse(
                            trip.getId(),
                            trip.getDestination(),
                            trip.getStartDate(),
                            trip.getEndDate(),
                            trip.getStatus().name(),
                            member.getRole().name()
                    );
                })
                .toList();
    }

    /**
     * Returns non-finalized trips that have not yet ended.
     * Invite codes are deliberately excluded.
     */
    @Transactional(readOnly = true)
    public List<CurrentTripResponse> getCurrentTrips(String email) {

        User user = userRepository.findByEmail(email)
                .orElseThrow(() ->
                        new IllegalArgumentException("User not found"));

        LocalDate today = LocalDate.now();

        return tripMemberRepository.findByUserId(user.getId())
                .stream()
                .filter(member -> {
                    Trip trip = member.getTrip();

                    return trip.getStatus() != Trip.Status.FINALIZED
                            && (trip.getEndDate() == null
                            || !trip.getEndDate().isBefore(today));
                })
                .sorted(Comparator.comparing(
                        (TripMember member) -> member.getTrip().getStartDate(),
                        Comparator.nullsLast(Comparator.naturalOrder())
                ))
                .map(member -> {
                    Trip trip = member.getTrip();
                    User leader = trip.getLeader();

                    return new CurrentTripResponse(
                            trip.getId(),
                            trip.getDestination(),
                            trip.getStartDate(),
                            trip.getEndDate(),
                            trip.getStatus().name(),
                            member.getRole().name(),
                            leader.getId(),
                            leader.getFullName(),
                            Math.toIntExact(
                                    tripMemberRepository.countByTripId(trip.getId())),
                            trip.getMaxParticipants(),
                            trip.isRoomLocked(),
                            member.getJoinedAt()
                    );
                })
                .toList();
    }
}
