package com.tripwarroom.tripplanner.controller;

import com.tripwarroom.tripplanner.dto.RegisterRequest;
import com.tripwarroom.tripplanner.dto.LoginRequest;
import com.tripwarroom.tripplanner.dto.UserResponse;
import com.tripwarroom.tripplanner.dto.AuthResponse;
import com.tripwarroom.tripplanner.entity.User;
import com.tripwarroom.tripplanner.service.UserService;
import com.tripwarroom.tripplanner.service.RefreshTokenService;
import com.tripwarroom.tripplanner.dto.RefreshTokenRequest;
import com.tripwarroom.tripplanner.service.TripAuthorizationService;
import com.tripwarroom.tripplanner.security.JwtService;
import com.tripwarroom.tripplanner.security.WebSocketTicketService;

import jakarta.validation.Valid;

import org.springframework.http.HttpStatus;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.security.core.context.ReactiveSecurityContextHolder;

import reactor.core.publisher.Mono;
import reactor.core.scheduler.Schedulers;

import java.math.BigDecimal;
import java.util.HashMap;
import java.util.Map;

@RestController
@RequestMapping("/api/auth")
public class UserController {

    private final UserService userService;
    private final JwtService jwtService;
    private final TripAuthorizationService authorizationService;
    private final WebSocketTicketService ticketService;
    private final RefreshTokenService refreshTokenService;

    // Compatibility constructor for existing callers.
    public UserController(
            UserService userService,
            JwtService jwtService,
            TripAuthorizationService authorizationService,
            WebSocketTicketService ticketService) {
        this(userService, jwtService, authorizationService,
                ticketService, null);
    }

    @Autowired
    public UserController(
            UserService userService,
            JwtService jwtService,
            TripAuthorizationService authorizationService,
            WebSocketTicketService ticketService,
            RefreshTokenService refreshTokenService) {

        this.userService = userService;
        this.jwtService = jwtService;
        this.authorizationService = authorizationService;
        this.ticketService = ticketService;
        this.refreshTokenService = refreshTokenService;
    }

    @PostMapping("/register")
    public Mono<UserResponse> registerUser(
            @Valid @RequestBody RegisterRequest request) {

        return Mono.fromCallable(() -> {
            try {
                User user = userService.registerUser(
                        request.getFullName(),
                        request.getEmail(),
                        request.getPassword()
                );

                return new UserResponse(
                        user.getId(),
                        user.getFullName(),
                        user.getEmail(),
                        user.getCreatedAt()
                );

            } catch (IllegalArgumentException exception) {
                throw new ResponseStatusException(
                        HttpStatus.CONFLICT,
                        exception.getMessage()
                );
            }
        }).subscribeOn(Schedulers.boundedElastic());
    }

    @PostMapping("/login")
    public Mono<AuthResponse> loginUser(
            @Valid @RequestBody LoginRequest request) {

        return Mono.fromCallable(() -> {
            try {
                User user = userService.loginUser(
                        request.getEmail(),
                        request.getPassword()
                );

                String token = jwtService.generateToken(user.getEmail());
                String refreshToken = refreshTokenService.issue(user);

                UserResponse userResponse = new UserResponse(
                        user.getId(),
                        user.getFullName(),
                        user.getEmail(),
                        user.getCreatedAt()
                );

                return new AuthResponse(token, refreshToken, "Bearer", 3600, userResponse);

            } catch (IllegalArgumentException exception) {
                throw new ResponseStatusException(
                        HttpStatus.UNAUTHORIZED,
                        "Invalid email or password"
                );
            }
        }).subscribeOn(Schedulers.boundedElastic());
    }

    @PostMapping("/refresh")
    public Mono<AuthResponse> refreshAccessToken(
            @Valid @RequestBody RefreshTokenRequest request) {

        return Mono.fromCallable(() -> {
            try {
                RefreshTokenService.RefreshResult result =
                        refreshTokenService.rotate(request.getRefreshToken());

                User user = result.user();
                String accessToken = jwtService.generateToken(user.getEmail());

                UserResponse userResponse = new UserResponse(
                        user.getId(),
                        user.getFullName(),
                        user.getEmail(),
                        user.getCreatedAt());

                return new AuthResponse(
                        accessToken,
                        result.refreshToken(),
                        "Bearer",
                        3600,
                        userResponse);

            } catch (IllegalArgumentException exception) {
                throw new ResponseStatusException(
                        HttpStatus.UNAUTHORIZED,
                        "Refresh token is invalid, expired, or already used");
            }
        }).subscribeOn(Schedulers.boundedElastic());
    }

    @PostMapping("/logout")
    public Mono<Map<String, String>> logout(
            @Valid @RequestBody RefreshTokenRequest request) {

        return Mono.fromCallable(() -> {
            refreshTokenService.revoke(request.getRefreshToken());
            return Map.of("message", "Logged out successfully");
        }).subscribeOn(Schedulers.boundedElastic());
    }
    @GetMapping("/me")
    public Mono<Map<String, String>> getCurrentUser() {

        return ReactiveSecurityContextHolder.getContext()
                .map(context -> {
                    String email = context.getAuthentication().getName();

                    return Map.of(
                            "message", "You are authenticated!",
                            "email", email
                    );
                });
    }

    @PostMapping("/ws-ticket")
    public Mono<WebSocketTicketService.Ticket> createWebSocketTicket(
            @RequestParam Long tripId) {

        return ReactiveSecurityContextHolder.getContext()
                .switchIfEmpty(Mono.error(
                        new ResponseStatusException(
                                HttpStatus.UNAUTHORIZED,
                                "Authentication required")))
                .flatMap(context -> {
                    String email = context.getAuthentication().getName();

                    return Mono.fromCallable(() -> {
                        authorizationService.requireMembership(tripId, email);
                        return ticketService.issue(tripId, email);
                    }).subscribeOn(Schedulers.boundedElastic());
                });
    }

    @GetMapping("/me/budget-ceiling")
    public Mono<Map<String, Object>> getCurrentUserBudgetCeiling() {

        return ReactiveSecurityContextHolder.getContext()
                .switchIfEmpty(Mono.error(
                        new ResponseStatusException(
                                HttpStatus.UNAUTHORIZED,
                                "Authentication required")))
                .flatMap(context -> {
                    String email = context.getAuthentication().getName();

                    return Mono.fromCallable(() -> {
                        try {
                            Map<String, Object> response = new HashMap<>();
                            response.put(
                                    "budgetCeiling",
                                    userService.getBudgetCeiling(email)
                            );
                            return response;
                        } catch (IllegalArgumentException exception) {
                            throw new ResponseStatusException(
                                    HttpStatus.NOT_FOUND,
                                    exception.getMessage()
                            );
                        }
                    }).subscribeOn(Schedulers.boundedElastic());
                });
    }

    @PutMapping("/me/budget-ceiling")
    public Mono<Map<String, Object>> updateCurrentUserBudgetCeiling(
            @RequestBody Map<String, Object> request) {

        return ReactiveSecurityContextHolder.getContext()
                .switchIfEmpty(Mono.error(
                        new ResponseStatusException(
                                HttpStatus.UNAUTHORIZED,
                                "Authentication required")))
                .flatMap(context -> {
                    String email = context.getAuthentication().getName();

                    return Mono.fromCallable(() -> {
                        if (request == null ||
                                !request.containsKey("budgetCeiling")) {
                            throw new ResponseStatusException(
                                    HttpStatus.BAD_REQUEST,
                                    "budgetCeiling field is required"
                            );
                        }

                        Object rawValue = request.get("budgetCeiling");
                        BigDecimal budgetCeiling = null;

                        if (rawValue != null) {
                            try {
                                budgetCeiling = new BigDecimal(
                                        rawValue.toString()
                                );
                            } catch (NumberFormatException exception) {
                                throw new ResponseStatusException(
                                        HttpStatus.BAD_REQUEST,
                                        "budgetCeiling must be a valid number"
                                );
                            }
                        }

                        try {
                            User user = userService.updateBudgetCeiling(
                                    email,
                                    budgetCeiling
                            );

                            Map<String, Object> response = new HashMap<>();
                            response.put("message", "Budget preference updated");
                            response.put(
                                    "budgetCeiling",
                                    user.getBudgetCeiling()
                            );
                            return response;

                        } catch (IllegalArgumentException exception) {
                            throw new ResponseStatusException(
                                    HttpStatus.BAD_REQUEST,
                                    exception.getMessage()
                            );
                        }
                    }).subscribeOn(Schedulers.boundedElastic());
                });
    }}