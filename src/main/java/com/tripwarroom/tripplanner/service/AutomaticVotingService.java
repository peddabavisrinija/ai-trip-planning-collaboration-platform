package com.tripwarroom.tripplanner.service;

import com.tripwarroom.tripplanner.entity.*;
import com.tripwarroom.tripplanner.repository.*;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.*;

@Service
public class AutomaticVotingService {

    private final ItineraryItemRepository itemRepository;
    private final VenueRepository venueRepository;
    private final VoteSessionRepository sessionRepository;
    private final VoteOptionRepository optionRepository;
    private final TripAuthorizationService authorizationService;
    private final TripRealtimeEventPublisher eventPublisher;

    public AutomaticVotingService(
            ItineraryItemRepository itemRepository,
            VenueRepository venueRepository,
            VoteSessionRepository sessionRepository,
            VoteOptionRepository optionRepository,
            TripAuthorizationService authorizationService,
            TripRealtimeEventPublisher eventPublisher) {

        this.itemRepository = itemRepository;
        this.venueRepository = venueRepository;
        this.sessionRepository = sessionRepository;
        this.optionRepository = optionRepository;
        this.authorizationService = authorizationService;
        this.eventPublisher = eventPublisher;
    }

    @Transactional
    public Map<String, Object> proposeAlternative(
            Long tripId,
            Long itemId,
            String email,
            Long proposedVenueId) {

        authorizationService.requireUnmutedMembership(tripId, email);

        TripMember member = authorizationService.requireAnyRole(
                tripId,
                email,
                TripMember.Role.PLANNER,
                TripMember.Role.LEADER
        );

        if (proposedVenueId == null || proposedVenueId <= 0) {
            throw new IllegalArgumentException(
                    "A valid proposed venue ID is required");
        }

        ItineraryItem item = itemRepository
                .findByIdAndTripId(itemId, tripId)
                .orElseThrow(() -> new IllegalArgumentException(
                        "Itinerary item not found"));

        if (item.getLifecycleStage()
                != ItineraryItem.LifecycleStage.DRAFTING) {
            throw new IllegalArgumentException(
                    "Only DRAFTING items can receive alternative proposals");
        }

        if (sessionRepository.findByItineraryItem_Id(itemId).isPresent()) {
            throw new IllegalArgumentException(
                    "A vote session already exists for this itinerary item");
        }

        Venue proposedVenue = venueRepository
                .findByIdAndActiveTrue(proposedVenueId)
                .orElseThrow(() -> new IllegalArgumentException(
                        "Proposed venue not found or inactive"));

        if (!proposedVenue.getDestination().equalsIgnoreCase(
                item.getTrip().getDestination())) {
            throw new IllegalArgumentException(
                    "Proposed venue destination must match the trip destination");
        }

        Long currentVenueId = item.getVenue().getId();

        if (currentVenueId.equals(proposedVenueId)) {
            throw new IllegalArgumentException(
                    "Proposed venue must differ from the current venue");
        }

        VoteSession session = new VoteSession();
        session.setItineraryItem(item);
        session.setOpenedBy(member.getUser());
        session.setClosesAt(LocalDateTime.now().plusMinutes(2));
        session.setStatus(VoteSession.Status.OPEN);

        session = sessionRepository.save(session);

        VoteOption currentOption = new VoteOption();
        currentOption.setVoteSession(session);
        currentOption.setVenue(item.getVenue());
        optionRepository.save(currentOption);

        VoteOption proposedOption = new VoteOption();
        proposedOption.setVoteSession(session);
        proposedOption.setVenue(proposedVenue);
        optionRepository.save(proposedOption);

        item.setLifecycleStage(ItineraryItem.LifecycleStage.VOTING);
        itemRepository.save(item);

        eventPublisher.publishAfterCommit(
                tripId,
                "trip.vote.open",
                Map.of(
                        "sessionId", session.getId(),
                        "itemId", item.getId(),
                        "status", session.getStatus().name(),
                        "source", "automatic_proposal"
                )
        );

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("sessionId", session.getId());
        result.put("itemId", item.getId());
        result.put("status", session.getStatus().name());
        result.put("openedAt", session.getOpenedAt());
        result.put("closesAt", session.getClosesAt());
        result.put("durationMinutes", 2);
        result.put("options", List.of(
                Map.of(
                        "venueId", item.getVenue().getId(),
                        "venueName", item.getVenue().getName()
                ),
                Map.of(
                        "venueId", proposedVenue.getId(),
                        "venueName", proposedVenue.getName()
                )
        ));

        return result;
    }
}
