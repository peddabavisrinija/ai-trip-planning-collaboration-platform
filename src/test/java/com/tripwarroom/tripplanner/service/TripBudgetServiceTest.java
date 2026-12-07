package com.tripwarroom.tripplanner.service;

import com.tripwarroom.tripplanner.dto.TripBudgetResponse;
import com.tripwarroom.tripplanner.dto.TripExpenseRequest;
import com.tripwarroom.tripplanner.entity.Trip;
import com.tripwarroom.tripplanner.entity.TripMember;
import com.tripwarroom.tripplanner.entity.User;
import com.tripwarroom.tripplanner.entity.TripExpense;
import com.tripwarroom.tripplanner.repository.TripRepository;
import com.tripwarroom.tripplanner.repository.TripMemberRepository;
import com.tripwarroom.tripplanner.repository.UserRepository;
import com.tripwarroom.tripplanner.repository.TripExpenseRepository;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class TripBudgetServiceTest {

    private static final Long TRIP_ID = 1L;
    private static final String EMAIL = "leader@example.com";

    @Mock private TripRepository tripRepository;
    @Mock private TripMemberRepository memberRepository;
    @Mock private UserRepository userRepository;
    @Mock private TripExpenseRepository expenseRepository;
    @Mock private TripRealtimeEventPublisher eventPublisher;
    @Mock private TripAuthorizationService authorizationService;

    private TripBudgetService service;
    private Trip trip;
    private User user1;
    private User user2;
    private List<TripExpense> savedExpenses;

    @BeforeEach
    void setUp() {
        service = new TripBudgetService(
            tripRepository,
            memberRepository,
            userRepository,
            expenseRepository,
            eventPublisher,
            authorizationService
        );

        trip = mock(Trip.class);
        user1 = mock(User.class);
        user2 = mock(User.class);
        savedExpenses = new ArrayList<>();

        when(trip.getId()).thenReturn(TRIP_ID);
        when(trip.getTotalBudget()).thenReturn(new BigDecimal("25000.00"));
        when(tripRepository.findById(TRIP_ID)).thenReturn(Optional.of(trip));

        when(user1.getId()).thenReturn(2L);
        when(user1.getFullName()).thenReturn("Test Leader");
        when(user1.getEmail()).thenReturn("leader@example.com");

        when(user2.getId()).thenReturn(8L);
        when(user2.getFullName()).thenReturn("Test Participant");
        when(user2.getEmail()).thenReturn("participant@example.com");

        when(userRepository.findByEmail(EMAIL)).thenReturn(Optional.of(user1));

        TripMember member1 = mock(TripMember.class);
        TripMember member2 = mock(TripMember.class);

        when(member1.getUser()).thenReturn(user1);
        when(member2.getUser()).thenReturn(user2);

        when(memberRepository.findByTripId(TRIP_ID))
            .thenReturn(List.of(member1, member2));

        when(expenseRepository.findByTrip_IdOrderByCreatedAtDesc(TRIP_ID))
            .thenAnswer(invocation -> new ArrayList<>(savedExpenses));

        when(expenseRepository.saveAndFlush(any(TripExpense.class)))
            .thenAnswer(invocation -> {
                TripExpense expense = invocation.getArgument(0);
                savedExpenses.add(expense);
                return expense;
            });
    }

    private TripExpenseRequest request(
        String amount,
        String splitType,
        BigDecimal weight1,
        BigDecimal weight2
    ) {
        return new TripExpenseRequest(
            "Automated budget test",
            new BigDecimal(amount),
            splitType,
            List.of(
                new TripExpenseRequest.ParticipantShareRequest(2L, weight1),
                new TripExpenseRequest.ParticipantShareRequest(8L, weight2)
            )
        );
    }

    @Test
    void equalSplitMustAllocateAmountCorrectly() {
        TripBudgetResponse response = service.addExpense(
            TRIP_ID,
            EMAIL,
            request("1000.00", "EQUAL",
                new BigDecimal("3"), BigDecimal.ONE)
        );

        var shares = response.expenses().get(0).shares();

        assertEquals(new BigDecimal("500.00"), shares.get(0).shareAmount());
        assertEquals(new BigDecimal("500.00"), shares.get(1).shareAmount());
        assertEquals(new BigDecimal("1000.00"), response.totalSpent());
    }

    @Test
    void weightedSplitMustAllocateAccordingToWeights() {
        TripBudgetResponse response = service.addExpense(
            TRIP_ID,
            EMAIL,
            request("1000.00", "WEIGHTED",
                new BigDecimal("3"), BigDecimal.ONE)
        );

        var shares = response.expenses().get(0).shares();

        assertEquals(new BigDecimal("750.00"), shares.get(0).shareAmount());
        assertEquals(new BigDecimal("250.00"), shares.get(1).shareAmount());
        assertEquals(new BigDecimal("1000.00"), response.totalSpent());
    }

    @Test
    void equalSplitMustAllocateRemainderWithoutLosingCents() {
        TripBudgetResponse response = service.addExpense(
            TRIP_ID,
            EMAIL,
            new TripExpenseRequest(
                "Rounding test",
                new BigDecimal("1000.01"),
                "EQUAL",
                List.of(
                    new TripExpenseRequest.ParticipantShareRequest(2L, BigDecimal.ONE),
                    new TripExpenseRequest.ParticipantShareRequest(8L, BigDecimal.ONE)
                )
            )
        );

        var shares = response.expenses().get(0).shares();

        assertEquals(new BigDecimal("500.01"), shares.get(0).shareAmount());
        assertEquals(new BigDecimal("500.00"), shares.get(1).shareAmount());

        assertEquals(
            new BigDecimal("1000.01"),
            shares.get(0).shareAmount().add(shares.get(1).shareAmount())
        );
    }

    @Test
    void expenseMustUpdateRunningParticipantTotals() {
        TripBudgetResponse response = service.addExpense(
            TRIP_ID,
            EMAIL,
            request("1000.00", "EQUAL", BigDecimal.ONE, BigDecimal.ONE)
        );

        assertEquals(2, response.participantTotals().size());
        assertEquals(new BigDecimal("500.00"),
            response.participantTotals().get(0).totalOwed());
        assertEquals(new BigDecimal("500.00"),
            response.participantTotals().get(1).totalOwed());
    }

    @Test
    void expenseMustDetectBudgetBreach() {
        TripBudgetResponse response = service.addExpense(
            TRIP_ID,
            EMAIL,
            request("26000.00", "EQUAL", BigDecimal.ONE, BigDecimal.ONE)
        );

        assertTrue(response.overBudget());
        assertEquals(new BigDecimal("-1000.00"), response.remainingBudget());

        verify(eventPublisher).publishAfterCommit(
            eq(TRIP_ID),
            eq("trip.board.conflict"),
            any()
        );
    }

    @Test
    void expenseWithinBudgetMustNotPublishBreachConflict() {
        TripBudgetResponse response = service.addExpense(
            TRIP_ID,
            EMAIL,
            request("1000.00", "EQUAL", BigDecimal.ONE, BigDecimal.ONE)
        );

        assertFalse(response.overBudget());

        verify(eventPublisher, never()).publishAfterCommit(
            eq(TRIP_ID),
            eq("trip.board.conflict"),
            any()
        );
    }

    @Test
    void everyExpenseMustPublishBudgetUpdate() {
        service.addExpense(
            TRIP_ID,
            EMAIL,
            request("100.00", "EQUAL", BigDecimal.ONE, BigDecimal.ONE)
        );

        verify(eventPublisher).publishAfterCommit(
            eq(TRIP_ID),
            eq("trip.budget.update"),
            any()
        );
    }

    @Test
    void expenseMustRejectZeroOrNegativeAmount() {
        assertThrows(IllegalArgumentException.class, () ->
            service.addExpense(TRIP_ID, EMAIL,
                request("0.00", "EQUAL", BigDecimal.ONE, BigDecimal.ONE))
        );

        assertThrows(IllegalArgumentException.class, () ->
            service.addExpense(TRIP_ID, EMAIL,
                request("-10.00", "EQUAL", BigDecimal.ONE, BigDecimal.ONE))
        );
    }

    @Test
    void expenseMustRejectMoreThanTwoDecimalPlaces() {
        assertThrows(IllegalArgumentException.class, () ->
            service.addExpense(TRIP_ID, EMAIL,
                request("10.001", "EQUAL", BigDecimal.ONE, BigDecimal.ONE))
        );
    }

    @Test
    void expenseMustRejectUnsupportedSplitType() {
        assertThrows(IllegalArgumentException.class, () ->
            service.addExpense(TRIP_ID, EMAIL,
                request("100.00", "RANDOM", BigDecimal.ONE, BigDecimal.ONE))
        );
    }

    @Test
    void expenseMustRejectDuplicateParticipants() {
        TripExpenseRequest duplicateRequest = new TripExpenseRequest(
            "Duplicate participant test",
            new BigDecimal("100.00"),
            "EQUAL",
            List.of(
                new TripExpenseRequest.ParticipantShareRequest(2L, BigDecimal.ONE),
                new TripExpenseRequest.ParticipantShareRequest(2L, BigDecimal.ONE)
            )
        );

        assertThrows(IllegalArgumentException.class, () ->
            service.addExpense(TRIP_ID, EMAIL, duplicateRequest)
        );
    }

    @Test
    void expenseMustRejectParticipantWhoIsNotInTrip() {
        TripExpenseRequest invalidRequest = new TripExpenseRequest(
            "Non member test",
            new BigDecimal("100.00"),
            "EQUAL",
            List.of(
                new TripExpenseRequest.ParticipantShareRequest(2L, BigDecimal.ONE),
                new TripExpenseRequest.ParticipantShareRequest(99L, BigDecimal.ONE)
            )
        );

        assertThrows(IllegalArgumentException.class, () ->
            service.addExpense(TRIP_ID, EMAIL, invalidRequest)
        );
    }

    @Test
    void weightedSplitMustRejectNonPositiveWeight() {
        assertThrows(IllegalArgumentException.class, () ->
            service.addExpense(
                TRIP_ID,
                EMAIL,
                request("100.00", "WEIGHTED",
                    BigDecimal.ZERO, BigDecimal.ONE)
            )
        );
    }

    @Test
    void expenseMustRejectUnauthorizedRole() {
        doThrow(new IllegalArgumentException("Permission denied"))
            .when(authorizationService)
            .requireAnyRole(
                TRIP_ID,
                EMAIL,
                TripMember.Role.PLANNER,
                TripMember.Role.LEADER,
                TripMember.Role.ADMIN
            );

        assertThrows(IllegalArgumentException.class, () ->
            service.addExpense(
                TRIP_ID,
                EMAIL,
                request("100.00", "EQUAL", BigDecimal.ONE, BigDecimal.ONE)
            )
        );

        verifyNoInteractions(
            tripRepository,
            memberRepository,
            userRepository,
            expenseRepository
        );
    }

    @Test
    void equalSplitAcrossThreeParticipantsMustPreserveEveryCent() {
        User user3 = mock(User.class);
        when(user3.getId()).thenReturn(9L);
        when(user3.getFullName()).thenReturn("Third Participant");
        when(user3.getEmail()).thenReturn("third@example.com");

        TripMember member3 = mock(TripMember.class);
        when(member3.getUser()).thenReturn(user3);

        TripMember member1 = createMember(user1);
        TripMember member2 = createMember(user2);

        when(memberRepository.findByTripId(TRIP_ID))
            .thenReturn(List.of(member1, member2, member3));

        TripExpenseRequest request = new TripExpenseRequest(
            "Three person rounding test",
            new BigDecimal("10.00"),
            "EQUAL",
            List.of(
                new TripExpenseRequest.ParticipantShareRequest(2L, BigDecimal.ONE),
                new TripExpenseRequest.ParticipantShareRequest(8L, BigDecimal.ONE),
                new TripExpenseRequest.ParticipantShareRequest(9L, BigDecimal.ONE)
            )
        );

        TripBudgetResponse response = service.addExpense(TRIP_ID, EMAIL, request);
        var shares = response.expenses().get(0).shares();

        assertEquals(new BigDecimal("3.34"), shares.get(0).shareAmount());
        assertEquals(new BigDecimal("3.33"), shares.get(1).shareAmount());
        assertEquals(new BigDecimal("3.33"), shares.get(2).shareAmount());

        BigDecimal allocated = shares.stream()
            .map(TripBudgetResponse.ExpenseShareSummary::shareAmount)
            .reduce(BigDecimal.ZERO, BigDecimal::add);

        assertEquals(new BigDecimal("10.00"), allocated);
    }

    @Test
    void multipleExpensesMustAccumulateParticipantTotalsCorrectly() {
        service.addExpense(
            TRIP_ID,
            EMAIL,
            request("100.00", "EQUAL", BigDecimal.ONE, BigDecimal.ONE)
        );

        TripBudgetResponse response = service.addExpense(
            TRIP_ID,
            EMAIL,
            request("80.00", "WEIGHTED",
                new BigDecimal("3"), BigDecimal.ONE)
        );

        assertEquals(new BigDecimal("180.00"), response.totalSpent());
        assertEquals(new BigDecimal("24820.00"), response.remainingBudget());

        assertEquals(2, response.participantTotals().size());
        assertEquals(new BigDecimal("110.00"),
            response.participantTotals().get(0).totalOwed());
        assertEquals(new BigDecimal("70.00"),
            response.participantTotals().get(1).totalOwed());
    }

    private TripMember createMember(User user) {
        TripMember member = mock(TripMember.class);
        when(member.getUser()).thenReturn(user);
        return member;
    }}