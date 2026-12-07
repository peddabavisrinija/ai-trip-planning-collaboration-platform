package com.tripwarroom.tripplanner.service;

import com.tripwarroom.tripplanner.entity.*;
import com.tripwarroom.tripplanner.repository.*;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.*;

@Service
public class VotingService {

    private final VoteSessionRepository sessionRepository;
    private final VoteOptionRepository optionRepository;
    private final ItemVoteRepository voteRepository;
    private final ItineraryItemRepository itemRepository;
    private final VenueRepository venueRepository;
    private final UserRepository userRepository;
    private final TripAuthorizationService authorizationService;
    private final TripRealtimeEventPublisher eventPublisher;

    public VotingService(
            VoteSessionRepository sessionRepository,
            VoteOptionRepository optionRepository,
            ItemVoteRepository voteRepository,
            ItineraryItemRepository itemRepository,
            VenueRepository venueRepository,
            UserRepository userRepository,
            TripAuthorizationService authorizationService,
            TripRealtimeEventPublisher eventPublisher) {
        this.sessionRepository = sessionRepository;
        this.optionRepository = optionRepository;
        this.voteRepository = voteRepository;
        this.itemRepository = itemRepository;
        this.venueRepository = venueRepository;
        this.userRepository = userRepository;
        this.authorizationService = authorizationService;
        this.eventPublisher = eventPublisher;
    }

    @Transactional
    public Map<String, Object> openVote(
            Long tripId, Long itemId, String email,
            List<Long> venueIds, Integer durationMinutes) {

        authorizationService.requireUnmutedMembership(tripId, email);

        TripMember leader = authorizationService.requireAnyRole(
                tripId, email, TripMember.Role.LEADER);

        if (durationMinutes == null) durationMinutes = 2;
        if (durationMinutes < 1 || durationMinutes > 60)
            throw new IllegalArgumentException(
                    "Vote duration must be between 1 and 60 minutes");

        if (venueIds == null || venueIds.isEmpty())
            throw new IllegalArgumentException("At least two venue options are required");

        ItineraryItem item = itemRepository.findByIdAndTripId(itemId, tripId)
                .orElseThrow(() -> new IllegalArgumentException("Itinerary item not found"));

        if (item.getLifecycleStage() != ItineraryItem.LifecycleStage.DRAFTING)
            throw new IllegalArgumentException("Only DRAFTING items can enter voting");

        if (sessionRepository.findByItineraryItem_Id(itemId).isPresent())
            throw new IllegalArgumentException("A vote session already exists for this item");

        LinkedHashSet<Long> uniqueIds = new LinkedHashSet<>(venueIds);
        uniqueIds.add(item.getVenue().getId());

        if (uniqueIds.size() < 2)
            throw new IllegalArgumentException("At least two different venues are required");

        VoteSession session = new VoteSession();
        session.setItineraryItem(item);
        session.setOpenedBy(leader.getUser());
        session.setClosesAt(LocalDateTime.now().plusMinutes(durationMinutes));
        session.setStatus(VoteSession.Status.OPEN);
        session = sessionRepository.save(session);

        for (Long venueId : uniqueIds) {
            Venue venue = venueRepository.findByIdAndActiveTrue(venueId)
                    .orElseThrow(() -> new IllegalArgumentException(
                            "Venue not found or inactive: " + venueId));

            if (!venue.getDestination().equalsIgnoreCase(
                    item.getTrip().getDestination()))
                throw new IllegalArgumentException(
                        "All vote venues must match the trip destination");

            VoteOption option = new VoteOption();
            option.setVoteSession(session);
            option.setVenue(venue);
            optionRepository.save(option);
        }

        item.setLifecycleStage(ItineraryItem.LifecycleStage.VOTING);
        itemRepository.save(item);

        Map<String, Object> result = sessionResult(session);

        eventPublisher.publishAfterCommit(
                tripId,
                "trip.vote.open",
                Map.of("session", result)
        );

        return result;
    }

    @Transactional
    public Map<String, Object> castVote(Long tripId, Long itemId, Long sessionId, String email, Long venueId) {

        TripMember member = authorizationService.requireUnmutedMembership(tripId, email);

        VoteSession session = sessionRepository.findByIdForUpdate(sessionId)
                .orElseThrow(() -> new IllegalArgumentException("Vote session not found"));

        validateSessionTrip(session, tripId);
        validateSessionItem(session, itemId);

        if (session.getStatus() != VoteSession.Status.OPEN)
            throw new IllegalArgumentException("This vote is no longer open");

        if (!LocalDateTime.now().isBefore(session.getClosesAt()))
            throw new IllegalArgumentException("Voting deadline has passed");

        VoteOption option = optionRepository.findByVoteSession_Id(sessionId)
                .stream()
                .filter(o -> o.getVenue().getId().equals(venueId))
                .findFirst()
                .orElseThrow(() -> new IllegalArgumentException(
                        "Selected venue is not a voting option"));

        ItemVoteId id = new ItemVoteId(
                session.getItineraryItem().getId(), member.getUser().getId());

        ItemVote vote = voteRepository.findById(id).orElseGet(ItemVote::new);
        vote.setItineraryItem(session.getItineraryItem());
        vote.setUser(member.getUser());
        vote.setChoiceVenue(option.getVenue());
        voteRepository.save(vote);

        Map<String, Object> result = sessionResult(session);

        eventPublisher.publishAfterCommit(
                tripId,
                "trip.vote.cast",
                Map.of(
                        "sessionId", sessionId,
                        "itemId", session.getItineraryItem().getId(),
                        "voterId", member.getUser().getId(),
                        "venueId", venueId,
                        "session", result
                )
        );

        return result;
    }

    @Transactional(readOnly = true)
    public Map<String, Object> getVote(Long tripId, Long itemId, Long sessionId, String email) {

        authorizationService.requireMembership(tripId, email);

        VoteSession session = sessionRepository.findById(sessionId)
                .orElseThrow(() -> new IllegalArgumentException("Vote session not found"));

        validateSessionTrip(session, tripId);
        validateSessionItem(session, itemId);
        return sessionResult(session);
    }

    @Transactional
    public Map<String, Object> resolveTie(Long tripId, Long itemId, Long sessionId, String email, Long venueId) {

        authorizationService.requireUnmutedMembership(tripId, email);

        TripMember leader = authorizationService.requireAnyRole(
                tripId, email, TripMember.Role.LEADER);

        VoteSession session = sessionRepository.findByIdForUpdate(sessionId)
                .orElseThrow(() -> new IllegalArgumentException("Vote session not found"));

        validateSessionTrip(session, tripId);
        validateSessionItem(session, itemId);

        if (session.getStatus() != VoteSession.Status.TIED)
            throw new IllegalArgumentException("This vote is not awaiting a tie-break");

        VoteOption option = optionRepository.findByVoteSession_Id(sessionId)
                .stream()
                .filter(o -> o.getVenue().getId().equals(venueId))
                .findFirst()
                .orElseThrow(() -> new IllegalArgumentException(
                        "Selected venue is not a voting option"));

        return finishVote(session, option.getVenue());
    }

    @Scheduled(fixedDelay = 1000)
    @Transactional
    public void resolveExpiredVotes() {
        List<VoteSession> expired =
                sessionRepository.findByStatusAndClosesAtLessThanEqual(
                        VoteSession.Status.OPEN, LocalDateTime.now());

        for (VoteSession candidate : expired) {
            VoteSession session = sessionRepository
                    .findByIdForUpdate(candidate.getId()).orElse(null);

            if (session == null
                    || session.getStatus() != VoteSession.Status.OPEN
                    || session.getClosesAt().isAfter(LocalDateTime.now()))
                continue;

            List<VoteOption> options =
                    optionRepository.findByVoteSession_Id(session.getId());

            long highest = -1;
            Venue winner = null;
            boolean tied = false;

            for (VoteOption option : options) {
                long count = voteRepository.countByItineraryItem_IdAndChoiceVenue_Id(
                        session.getItineraryItem().getId(),
                        option.getVenue().getId());

                if (count > highest) {
                    highest = count;
                    winner = option.getVenue();
                    tied = false;
                } else if (count == highest) {
                    tied = true;
                }
            }

            if (winner == null || tied) {
                session.setStatus(VoteSession.Status.TIED);
                sessionRepository.save(session);

                eventPublisher.publishAfterCommit(
                        session.getItineraryItem().getTrip().getId(),
                        "trip.vote.resolved",
                        Map.of("session", sessionResult(session))
                );
            } else {
                finishVote(session, winner);
            }
        }
    }

    private Map<String, Object> finishVote(
            VoteSession session, Venue winner) {

        ItineraryItem item = session.getItineraryItem();
        item.setVenue(winner);
        item.setLifecycleStage(ItineraryItem.LifecycleStage.LOCKED);
        itemRepository.save(item);

        session.setWinningVenue(winner);
        session.setStatus(VoteSession.Status.RESOLVED);
        session.setResolvedAt(LocalDateTime.now());
        sessionRepository.save(session);

        Map<String, Object> result = sessionResult(session);

        eventPublisher.publishAfterCommit(
                item.getTrip().getId(),
                "trip.vote.resolved",
                Map.of("session", result)
        );

        return result;
    }

    private void validateSessionTrip(VoteSession session, Long tripId) {
        if (!session.getItineraryItem().getTrip().getId().equals(tripId))
            throw new IllegalArgumentException("Vote does not belong to this trip");
    }

    private void validateSessionItem(VoteSession session, Long itemId) {
        if (!session.getItineraryItem().getId().equals(itemId))
            throw new IllegalArgumentException(
                    "Vote session does not belong to this itinerary item");
    }

    private Map<String, Object> sessionResult(VoteSession session) {
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("sessionId", session.getId());
        result.put("itemId", session.getItineraryItem().getId());
        result.put("status", session.getStatus());
        result.put("openedAt", session.getOpenedAt());
        result.put("closesAt", session.getClosesAt());
        result.put("resolvedAt", session.getResolvedAt());
        result.put("winningVenueId",
                session.getWinningVenue() == null
                        ? null : session.getWinningVenue().getId());

        List<Map<String, Object>> options = new ArrayList<>();

        for (VoteOption option :
                optionRepository.findByVoteSession_Id(session.getId())) {
            Map<String, Object> entry = new LinkedHashMap<>();
            entry.put("venueId", option.getVenue().getId());
            entry.put("venueName", option.getVenue().getName());
            entry.put("votes", voteRepository.countByItineraryItem_IdAndChoiceVenue_Id(
                    session.getItineraryItem().getId(),
                    option.getVenue().getId()));
            options.add(entry);
        }

        result.put("options", options);
        return result;
    }
}
