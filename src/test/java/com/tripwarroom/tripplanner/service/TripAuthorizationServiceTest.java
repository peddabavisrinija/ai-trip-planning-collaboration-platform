package com.tripwarroom.tripplanner.service;

import com.tripwarroom.tripplanner.entity.TripMember;
import com.tripwarroom.tripplanner.entity.User;
import com.tripwarroom.tripplanner.repository.TripMemberRepository;
import com.tripwarroom.tripplanner.repository.UserRepository;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.access.AccessDeniedException;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class TripAuthorizationServiceTest {

    @Mock
    private TripMemberRepository tripMemberRepository;

    @Mock
    private UserRepository userRepository;

    @InjectMocks
    private TripAuthorizationService authorizationService;

    private TripMember createMember(TripMember.Role role) {
        TripMember member = new TripMember();
        member.setRole(role);
        return member;
    }

    @Test
    void requireLeaderAllowsLeader() {
        TripMember member = createMember(TripMember.Role.LEADER);

        assertThatCode(() ->
                authorizationService.requireLeader(member)
        ).doesNotThrowAnyException();
    }

    @ParameterizedTest
    @EnumSource(
        value = TripMember.Role.class,
        names = {"VIEWER", "PLANNER", "ADMIN"}
    )
    void requireLeaderRejectsNonLeaderRoles(TripMember.Role role) {
        TripMember member = createMember(role);

        assertThatThrownBy(() ->
                authorizationService.requireLeader(member)
        )
                .isInstanceOf(AccessDeniedException.class)
                .hasMessageContaining("permission");
    }

    @Test
    void requireAnyRoleAllowsPlannerAndLeader() {
        TripMember planner = createMember(TripMember.Role.PLANNER);
        TripMember leader = createMember(TripMember.Role.LEADER);

        assertThatCode(() ->
                authorizationService.requireAnyRole(
                        planner,
                        TripMember.Role.PLANNER,
                        TripMember.Role.LEADER
                )
        ).doesNotThrowAnyException();

        assertThatCode(() ->
                authorizationService.requireAnyRole(
                        leader,
                        TripMember.Role.PLANNER,
                        TripMember.Role.LEADER
                )
        ).doesNotThrowAnyException();
    }

    @Test
    void requireAnyRoleRejectsViewerWhenNotAllowed() {
        TripMember viewer = createMember(TripMember.Role.VIEWER);

        assertThatThrownBy(() ->
                authorizationService.requireAnyRole(
                        viewer,
                        TripMember.Role.PLANNER,
                        TripMember.Role.LEADER
                )
        )
                .isInstanceOf(AccessDeniedException.class)
                .hasMessageContaining("permission");
    }

    @Test
    void requireMembershipReturnsCorrectMember() {
        User user = new User();
        user.setId(10L);
        user.setEmail("planner@example.com");

        TripMember member = createMember(TripMember.Role.PLANNER);

        when(userRepository.findByEmail("planner@example.com"))
                .thenReturn(Optional.of(user));

        when(tripMemberRepository.findByTripIdAndUserId(3L, 10L))
                .thenReturn(Optional.of(member));

        TripMember result = authorizationService.requireMembership(
                3L,
                "planner@example.com"
        );

        assertThat(result).isSameAs(member);
        assertThat(result.getRole())
                .isEqualTo(TripMember.Role.PLANNER);
    }

    @Test
    void requireMembershipRejectsNonMember() {
        User user = new User();
        user.setId(10L);

        when(userRepository.findByEmail("outsider@example.com"))
                .thenReturn(Optional.of(user));

        when(tripMemberRepository.findByTripIdAndUserId(3L, 10L))
                .thenReturn(Optional.empty());

        assertThatThrownBy(() ->
                authorizationService.requireMembership(
                        3L,
                        "outsider@example.com"
                )
        )
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("not a member");
    }
}