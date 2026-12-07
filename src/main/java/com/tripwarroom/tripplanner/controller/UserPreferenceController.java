package com.tripwarroom.tripplanner.controller;

import com.tripwarroom.tripplanner.dto.UpdateDietaryPreferencesRequest;
import com.tripwarroom.tripplanner.service.UserPreferenceService;

import jakarta.validation.Valid;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.context.ReactiveSecurityContextHolder;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import reactor.core.publisher.Mono;
import reactor.core.scheduler.Schedulers;

@RestController
@RequestMapping("/api/auth/me/preferences")
public class UserPreferenceController {

    private final UserPreferenceService preferenceService;

    public UserPreferenceController(UserPreferenceService preferenceService) {
        this.preferenceService = preferenceService;
    }

    @GetMapping
    public Mono<ResponseEntity<UserPreferenceService.PreferenceProfile>>
    getPreferences() {

        return ReactiveSecurityContextHolder.getContext()
                .switchIfEmpty(Mono.error(
                        new ResponseStatusException(
                                HttpStatus.UNAUTHORIZED,
                                "Authentication required")))
                .flatMap(context -> {
                    String email = context.getAuthentication().getName();

                    return Mono.fromCallable(() ->
                            preferenceService.getProfile(email))
                            .subscribeOn(Schedulers.boundedElastic())
                            .map(ResponseEntity::ok)
                            .onErrorMap(IllegalArgumentException.class,
                                    error -> new ResponseStatusException(
                                            HttpStatus.NOT_FOUND,
                                            error.getMessage()));
                });
    }

    @PutMapping
    public Mono<ResponseEntity<UserPreferenceService.PreferenceProfile>>
    updatePreferences(
            @Valid @RequestBody UpdateDietaryPreferencesRequest request) {

        return ReactiveSecurityContextHolder.getContext()
                .switchIfEmpty(Mono.error(
                        new ResponseStatusException(
                                HttpStatus.UNAUTHORIZED,
                                "Authentication required")))
                .flatMap(context -> {
                    String email = context.getAuthentication().getName();

                    return Mono.fromCallable(() ->
                            preferenceService.updateDietaryPreferences(
                                    email, request.dietaryTags()))
                            .subscribeOn(Schedulers.boundedElastic())
                            .map(ResponseEntity::ok)
                            .onErrorMap(IllegalArgumentException.class,
                                    error -> new ResponseStatusException(
                                            HttpStatus.BAD_REQUEST,
                                            error.getMessage()));
                });
    }
}