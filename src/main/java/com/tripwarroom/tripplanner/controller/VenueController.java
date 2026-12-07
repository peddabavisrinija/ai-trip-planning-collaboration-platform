
package com.tripwarroom.tripplanner.controller;

import com.tripwarroom.tripplanner.dto.VenueRequest;
import com.tripwarroom.tripplanner.dto.VenueResponse;
import com.tripwarroom.tripplanner.entity.Venue;
import com.tripwarroom.tripplanner.service.VenueService;
import com.tripwarroom.tripplanner.service.VenueDatasetImportService;
import com.tripwarroom.tripplanner.dto.DatasetImportResponse;
import org.springframework.http.codec.multipart.FilePart;
import org.springframework.core.io.buffer.DataBuffer;
import org.springframework.core.io.buffer.DataBufferUtils;
import org.springframework.web.bind.annotation.RequestPart;

import jakarta.validation.Valid;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import reactor.core.publisher.Mono;
import reactor.core.scheduler.Schedulers;

import java.util.List;

@RestController
@RequestMapping("/api/v1/venues")
public class VenueController {

    private final VenueService venueService;
    private final VenueDatasetImportService datasetImportService;

    public VenueController(VenueService venueService, VenueDatasetImportService datasetImportService) {
        this.venueService = venueService;
        this.datasetImportService = datasetImportService;
    }

    // GET active venues belonging to a destination.
    @GetMapping
    public Mono<List<VenueResponse>> getVenuesByDestination(
            @RequestParam String destination) {

        return Mono.fromCallable(() ->
                venueService.getVenuesByDestination(destination)
                        .stream()
                        .map(VenueResponse::new)
                        .toList()
        ).subscribeOn(Schedulers.boundedElastic());
    }

    // GET active venues by destination and category.
    @GetMapping("/category")
    public Mono<List<VenueResponse>> getVenuesByCategory(
            @RequestParam String destination,
            @RequestParam String category) {

        return Mono.fromCallable(() ->
                venueService.getVenuesByDestinationAndCategory(
                        destination,
                        category
                ).stream()
                        .map(VenueResponse::new)
                        .toList()
        ).subscribeOn(Schedulers.boundedElastic());
    }

    // GET one active venue by ID.
    @GetMapping("/{id}")
    public Mono<VenueResponse> getVenueById(
            @PathVariable Long id) {

        return Mono.fromCallable(() -> {
            try {
                Venue venue = venueService.getVenueById(id);
                return new VenueResponse(venue);

            } catch (IllegalArgumentException exception) {
                throw new ResponseStatusException(
                        HttpStatus.NOT_FOUND,
                        exception.getMessage()
                );
            }
        }).subscribeOn(Schedulers.boundedElastic());
    }

    // POST create a venue. Restricted to COMPANY_ADMIN by SecurityConfig.
    @PostMapping
    public Mono<ResponseEntity<VenueResponse>> createVenue(
            @Valid @RequestBody VenueRequest request) {

        return Mono.fromCallable(() -> {
            try {
                Venue venue = venueService.createVenue(request);

                return ResponseEntity
                        .status(HttpStatus.CREATED)
                        .body(new VenueResponse(venue));

            } catch (IllegalArgumentException exception) {
                throw new ResponseStatusException(
                        HttpStatus.BAD_REQUEST,
                        exception.getMessage()
                );
            }
        }).subscribeOn(Schedulers.boundedElastic());
    }

    // PUT update an existing venue. Restricted to COMPANY_ADMIN.
    @PutMapping("/{id}")
    public Mono<ResponseEntity<VenueResponse>> updateVenue(
            @PathVariable Long id,
            @Valid @RequestBody VenueRequest request) {

        return Mono.fromCallable(() -> {
            try {
                Venue venue = venueService.updateVenue(id, request);

                return ResponseEntity.ok(new VenueResponse(venue));

            } catch (IllegalArgumentException exception) {

                HttpStatus status = exception.getMessage() != null
                        && exception.getMessage().startsWith("Venue not found")
                        ? HttpStatus.NOT_FOUND
                        : HttpStatus.BAD_REQUEST;

                throw new ResponseStatusException(
                        status,
                        exception.getMessage()
                );
            }
        }).subscribeOn(Schedulers.boundedElastic());
    }

    // PATCH deactivate a venue without deleting it.
    @PatchMapping("/{id}/deactivate")
    public Mono<ResponseEntity<VenueResponse>> deactivateVenue(
            @PathVariable Long id) {

        return Mono.fromCallable(() -> {
            try {
                Venue venue = venueService.deactivateVenue(id);

                return ResponseEntity.ok(new VenueResponse(venue));

            } catch (IllegalArgumentException exception) {

                HttpStatus status = exception.getMessage() != null
                        && exception.getMessage().startsWith("Venue not found")
                        ? HttpStatus.NOT_FOUND
                        : HttpStatus.BAD_REQUEST;

                throw new ResponseStatusException(
                        status,
                        exception.getMessage()
                );
            }
        }).subscribeOn(Schedulers.boundedElastic());
    }

    // PATCH reactivate a previously deactivated venue.
    @PatchMapping("/{id}/activate")
    public Mono<ResponseEntity<VenueResponse>> activateVenue(
            @PathVariable Long id) {

        return Mono.fromCallable(() -> {
            try {
                Venue venue = venueService.activateVenue(id);

                return ResponseEntity.ok(new VenueResponse(venue));

            } catch (IllegalArgumentException exception) {

                HttpStatus status = exception.getMessage() != null
                        && exception.getMessage().startsWith("Venue not found")
                        ? HttpStatus.NOT_FOUND
                        : HttpStatus.BAD_REQUEST;

                throw new ResponseStatusException(
                        status,
                        exception.getMessage()
                );
            }
        }).subscribeOn(Schedulers.boundedElastic());
    }

    // Company-admin-only bulk CSV import. SecurityConfig already protects POST /api/v1/venues/**.
    @PostMapping(value = "/import", consumes = "multipart/form-data")
    public Mono<ResponseEntity<DatasetImportResponse>> importVenueDataset(
            @RequestPart("file") FilePart file) {

        return DataBufferUtils.join(file.content())
                .flatMap(buffer -> {
                    try {
                        if (buffer.readableByteCount() > 5 * 1024 * 1024) {
                            return Mono.error(new ResponseStatusException(
                                    HttpStatus.PAYLOAD_TOO_LARGE,
                                    "CSV file exceeds the 5 MB limit"));
                        }

                        byte[] bytes = new byte[buffer.readableByteCount()];
                        buffer.read(bytes);
                        return Mono.just(bytes);
                    } finally {
                        DataBufferUtils.release(buffer);
                    }
                })
                .flatMap(bytes ->
                        Mono.fromCallable(() ->
                                datasetImportService.importCsv(bytes))
                                .subscribeOn(Schedulers.boundedElastic())
                                .map(ResponseEntity::ok))
                .onErrorMap(IllegalArgumentException.class, ex ->
                        new ResponseStatusException(
                                HttpStatus.BAD_REQUEST, ex.getMessage()));
    }}
