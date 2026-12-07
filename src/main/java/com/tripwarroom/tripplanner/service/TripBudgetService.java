package com.tripwarroom.tripplanner.service;

import com.tripwarroom.tripplanner.dto.TripBudgetResponse;
import com.tripwarroom.tripplanner.dto.TripExpenseRequest;
import com.tripwarroom.tripplanner.entity.*;
import com.tripwarroom.tripplanner.repository.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.*;
import java.util.stream.Collectors;

@Service
public class TripBudgetService {
    private final TripRepository tripRepository;
    private final TripMemberRepository memberRepository;
    private final UserRepository userRepository;
    private final TripExpenseRepository expenseRepository;
    private final TripRealtimeEventPublisher eventPublisher;
    private final TripAuthorizationService authorizationService;
    private final TripCategoryBudgetRepository categoryBudgetRepository;

    @Autowired
    public TripBudgetService(
        TripRepository tripRepository,
        TripMemberRepository memberRepository,
        UserRepository userRepository,
        TripExpenseRepository expenseRepository,
        TripRealtimeEventPublisher eventPublisher,
        TripAuthorizationService authorizationService,
        TripCategoryBudgetRepository categoryBudgetRepository
    ) {
        this.tripRepository = tripRepository;
        this.memberRepository = memberRepository;
        this.userRepository = userRepository;
        this.expenseRepository = expenseRepository;
        this.eventPublisher = eventPublisher;
        this.authorizationService = authorizationService;
        this.categoryBudgetRepository = categoryBudgetRepository;
    }

    // Compatibility constructor for existing unit tests.
    public TripBudgetService(
        TripRepository tripRepository,
        TripMemberRepository memberRepository,
        UserRepository userRepository,
        TripExpenseRepository expenseRepository,
        TripRealtimeEventPublisher eventPublisher,
        TripAuthorizationService authorizationService
    ) {
        this(tripRepository, memberRepository, userRepository,
            expenseRepository, eventPublisher, authorizationService, null);
    }

    @Transactional
    public TripBudgetResponse addExpense(
        Long tripId, String email, TripExpenseRequest request
    ) {
        authorizationService.requireAnyRole(tripId, email,
            TripMember.Role.PLANNER,
            TripMember.Role.LEADER,
            TripMember.Role.ADMIN);

        if (request == null || request.description() == null ||
            request.description().isBlank() ||
            request.description().trim().length() > 150) {
            throw new IllegalArgumentException(
                "Description is required and must be 150 characters or fewer.");
        }

        if (request.amount() == null ||
            request.amount().compareTo(BigDecimal.ZERO) <= 0 ||
            request.amount().scale() > 2) {
            throw new IllegalArgumentException(
                "Amount must be positive and have at most two decimal places.");
        }

        String splitType = request.splitType() == null ? "EQUAL" :
            request.splitType().trim().toUpperCase(Locale.ROOT);

        if (!splitType.equals("EQUAL") && !splitType.equals("WEIGHTED")) {
            throw new IllegalArgumentException(
                "Split type must be EQUAL or WEIGHTED.");
        }

        String category = request.category() == null ? null :
            request.category().trim();

        if (category != null &&
            (category.isBlank() || category.length() > 80)) {
            throw new IllegalArgumentException(
                "Category must contain 1 to 80 characters.");
        }

        Trip trip = tripRepository.findById(tripId)
            .orElseThrow(() -> new IllegalArgumentException("Trip not found."));

        User creator = userRepository.findByEmail(email)
            .orElseThrow(() -> new IllegalArgumentException("User not found."));

        List<TripMember> members = memberRepository.findByTripId(tripId);

        Map<Long, User> tripUsers = members.stream()
            .collect(Collectors.toMap(
                m -> m.getUser().getId(), TripMember::getUser));

        List<TripExpenseRequest.ParticipantShareRequest> requested =
            request.participants() == null ? List.of() : request.participants();

        if (requested.isEmpty()) {
            throw new IllegalArgumentException(
                "At least one expense participant is required.");
        }

        Set<Long> uniqueIds = new HashSet<>();
        List<User> participants = new ArrayList<>();
        List<BigDecimal> weights = new ArrayList<>();

        for (var participant : requested) {
            if (participant == null || participant.userId() == null ||
                !uniqueIds.add(participant.userId())) {
                throw new IllegalArgumentException(
                    "Participants must have unique valid user IDs.");
            }

            User user = tripUsers.get(participant.userId());

            if (user == null) {
                throw new IllegalArgumentException(
                    "Every participant must belong to this trip.");
            }

            BigDecimal weight = splitType.equals("EQUAL") ?
                BigDecimal.ONE : participant.weight();

            if (weight == null ||
                weight.compareTo(BigDecimal.ZERO) <= 0 ||
                weight.precision() > 8 || weight.scale() > 4) {
                throw new IllegalArgumentException(
                    "Participant weights must be positive and have at most four decimal places.");
            }

            participants.add(user);
            weights.add(weight);
        }

        List<BigDecimal> shares = allocate(request.amount(), weights);

        TripExpense expense = new TripExpense();
        expense.setTrip(trip);
        expense.setCreatedBy(creator);
        expense.setDescription(request.description().trim());
        expense.setAmount(request.amount().setScale(2, RoundingMode.UNNECESSARY));
        expense.setSplitType(splitType);
        expense.setCategory(category);

        for (int i = 0; i < participants.size(); i++) {
            TripExpenseShare share = new TripExpenseShare();
            share.setUser(participants.get(i));
            share.setWeight(weights.get(i));
            share.setShareAmount(shares.get(i));
            expense.addShare(share);
        }

        expenseRepository.saveAndFlush(expense);

        TripBudgetResponse response = buildBudget(trip);

        eventPublisher.publishAfterCommit(
            tripId, "trip.budget.update", response);

        if (response.overBudget()) {
            eventPublisher.publishAfterCommit(
                tripId,
                "trip.board.conflict",
                Map.of(
                    "action", "budget_breach",
                    "tripId", tripId,
                    "totalBudget", response.totalBudget(),
                    "totalSpent", response.totalSpent()
                )
            );
        }

        if (category != null) {
            checkCategoryBudgetBreach(tripId, category);
        }

        return response;
    }

    @Transactional(readOnly = true)
    public TripBudgetResponse getBudget(Long tripId, String email) {
        authorizationService.requireMembership(tripId, email);

        Trip trip = tripRepository.findById(tripId)
            .orElseThrow(() -> new IllegalArgumentException("Trip not found."));

        return buildBudget(trip);
    }

    private void checkCategoryBudgetBreach(Long tripId, String category) {
        if (categoryBudgetRepository == null) {
            throw new IllegalStateException(
                "Category budget repository is not configured.");
        }

        Optional<TripCategoryBudget> configuredBudget =
            categoryBudgetRepository.findByTripIdAndCategoryIgnoreCase(
                tripId, category);

        if (configuredBudget.isEmpty()) {
            return;
        }

        BigDecimal ceiling = configuredBudget.get().getBudgetCeiling();

        BigDecimal categorySpent = expenseRepository
            .findByTrip_IdOrderByCreatedAtDesc(tripId)
            .stream()
            .filter(expense -> expense.getCategory() != null &&
                expense.getCategory().equalsIgnoreCase(category))
            .map(TripExpense::getAmount)
            .reduce(BigDecimal.ZERO, BigDecimal::add)
            .setScale(2, RoundingMode.HALF_UP);

        if (categorySpent.compareTo(ceiling) > 0) {
            eventPublisher.publishAfterCommit(
                tripId,
                "trip.board.conflict",
                Map.of(
                    "action", "category_budget_breach",
                    "tripId", tripId,
                    "category", category,
                    "budgetCeiling", ceiling,
                    "categorySpent", categorySpent
                )
            );
        }
    }

    private TripBudgetResponse buildBudget(Trip trip) {
        List<TripExpense> expenses =
            expenseRepository.findByTrip_IdOrderByCreatedAtDesc(trip.getId());

        BigDecimal spent = expenses.stream()
            .map(TripExpense::getAmount)
            .reduce(BigDecimal.ZERO, BigDecimal::add)
            .setScale(2, RoundingMode.HALF_UP);

        Map<Long, BigDecimal> totals = new LinkedHashMap<>();
        Map<Long, User> users = new LinkedHashMap<>();

        List<TripBudgetResponse.ExpenseSummary> expenseSummaries =
            expenses.stream().map(expense -> {
                List<TripBudgetResponse.ExpenseShareSummary> shareSummaries =
                    expense.getShares().stream().map(share -> {
                        Long userId = share.getUser().getId();
                        users.put(userId, share.getUser());
                        totals.merge(
                            userId, share.getShareAmount(), BigDecimal::add);

                        return new TripBudgetResponse.ExpenseShareSummary(
                            userId,
                            share.getUser().getFullName(),
                            share.getWeight(),
                            share.getShareAmount());
                    }).toList();

                return new TripBudgetResponse.ExpenseSummary(
                    expense.getId(),
                    expense.getDescription(),
                    expense.getAmount(),
                    expense.getSplitType(),
                    expense.getCreatedBy().getFullName(),
                    expense.getCreatedAt(),
                    shareSummaries,
                    expense.getCategory());
            }).toList();

        List<TripBudgetResponse.ParticipantTotal> participantTotals =
            totals.entrySet().stream().map(entry -> {
                User user = users.get(entry.getKey());

                return new TripBudgetResponse.ParticipantTotal(
                    entry.getKey(),
                    user.getFullName(),
                    user.getEmail(),
                    entry.getValue().setScale(2, RoundingMode.HALF_UP));
            }).toList();

        BigDecimal budget = trip.getTotalBudget() == null ?
            BigDecimal.ZERO :
            trip.getTotalBudget().setScale(2, RoundingMode.HALF_UP);

        BigDecimal remaining = budget.subtract(spent)
            .setScale(2, RoundingMode.HALF_UP);

        return new TripBudgetResponse(
            trip.getId(),
            budget,
            spent,
            remaining,
            spent.compareTo(budget) > 0,
            participantTotals,
            expenseSummaries);
    }

    private List<BigDecimal> allocate(
        BigDecimal amount, List<BigDecimal> weights
    ) {
        BigDecimal totalWeight = weights.stream()
            .reduce(BigDecimal.ZERO, BigDecimal::add);

        long totalCents = amount.movePointRight(2).longValueExact();

        List<BigDecimal> result = new ArrayList<>();
        List<BigDecimal> remainders = new ArrayList<>();
        long assigned = 0;

        for (BigDecimal weight : weights) {
            BigDecimal exactCents = BigDecimal.valueOf(totalCents)
                .multiply(weight)
                .divide(totalWeight, 12, RoundingMode.DOWN);

            long wholeCents = exactCents
                .setScale(0, RoundingMode.DOWN).longValueExact();

            assigned += wholeCents;
            result.add(BigDecimal.valueOf(wholeCents, 2));
            remainders.add(
                exactCents.subtract(BigDecimal.valueOf(wholeCents)));
        }

        long centsLeft = totalCents - assigned;

        List<Integer> order = new ArrayList<>();
        for (int i = 0; i < weights.size(); i++) {
            order.add(i);
        }

        order.sort((a, b) ->
            remainders.get(b).compareTo(remainders.get(a)));

        for (int i = 0; i < centsLeft; i++) {
            int index = order.get(i % order.size());
            result.set(
                index, result.get(index).add(new BigDecimal("0.01")));
        }

        return result;
    }
}