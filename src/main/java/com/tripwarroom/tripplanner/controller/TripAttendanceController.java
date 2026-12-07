package com.tripwarroom.tripplanner.controller;

import com.tripwarroom.tripplanner.service.TripAttendanceService;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.context.ReactiveSecurityContextHolder;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import reactor.core.publisher.Mono;
import reactor.core.scheduler.Schedulers;

import java.util.Map;

@RestController
@RequestMapping("/api/v1/trips")
public class TripAttendanceController {

    private final TripAttendanceService attendanceService;

    public TripAttendanceController(
            TripAttendanceService attendanceService) {
        this.attendanceService = attendanceService;
    }

    @PatchMapping("/{tripId}/attendance/me")
    public Mono<Map<String, Object>> updateMyAttendance(
            @PathVariable Long tripId,
            @RequestParam boolean attending) {

        return ReactiveSecurityContextHolder.getContext()
                .switchIfEmpty(Mono.error(
                        new ResponseStatusException(
                                HttpStatus.UNAUTHORIZED,
                                "Authentication required")))
                .flatMap(context -> {
                    String email = context.getAuthentication().getName();

                    return Mono.fromCallable(() ->
                            attendanceService.updateMyAttendance(
                                    tripId, email, attending))
                            .subscribeOn(Schedulers.boundedElastic());
                });
    }
}
