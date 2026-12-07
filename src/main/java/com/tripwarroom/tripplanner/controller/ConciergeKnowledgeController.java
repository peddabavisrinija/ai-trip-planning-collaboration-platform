package com.tripwarroom.tripplanner.controller;

import com.tripwarroom.tripplanner.service.ConciergeKnowledgeService;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.codec.multipart.FilePart;
import org.springframework.core.io.buffer.DataBuffer;
import org.springframework.core.io.buffer.DataBufferLimitException;
import org.springframework.core.io.buffer.DataBufferUtils;
import org.springframework.security.core.context.ReactiveSecurityContextHolder;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import reactor.core.publisher.Mono;
import reactor.core.scheduler.Schedulers;

import java.util.List;
import java.util.Map;
import java.util.NoSuchElementException;

@RestController
@RequestMapping("/api/v1/concierge/knowledge")
public class ConciergeKnowledgeController {

    private final ConciergeKnowledgeService knowledgeService;

    public ConciergeKnowledgeController(
            ConciergeKnowledgeService knowledgeService) {
        this.knowledgeService = knowledgeService;
    }

    @PostMapping(value = "/documents", consumes = "multipart/form-data")
    public Mono<ResponseEntity<Map<String, Object>>> uploadDocument(
            @RequestPart("file") FilePart file,
            @RequestPart("title") String title,
            @RequestPart("destination") String destination) {

        return ReactiveSecurityContextHolder.getContext()
                .switchIfEmpty(Mono.error(new ResponseStatusException(
                        HttpStatus.UNAUTHORIZED,
                        "Authentication required")))
                .flatMap(context -> {
                    String email = context.getAuthentication().getName();

                    return DataBufferUtils.join(file.content(), 2 * 1024 * 1024)
                            .onErrorMap(
                                    DataBufferLimitException.class,
                                    exception -> new ResponseStatusException(
                                            HttpStatus.PAYLOAD_TOO_LARGE,
                                            "Document exceeds the 2 MB limit"))
                            .flatMap(buffer -> {
                                try {
                                    if (buffer.readableByteCount()
                                            > 2 * 1024 * 1024) {
                                        return Mono.error(
                                                new ResponseStatusException(
                                                        HttpStatus.PAYLOAD_TOO_LARGE,
                                                        "Document exceeds the 2 MB limit"));
                                    }

                                    byte[] bytes =
                                            new byte[buffer.readableByteCount()];
                                    buffer.read(bytes);

                                    return Mono.fromCallable(() ->
                                            knowledgeService.ingest(
                                                    bytes,
                                                    file.filename(),
                                                    title,
                                                    destination,
                                                    email))
                                            .subscribeOn(Schedulers.boundedElastic())
                                            .map(ResponseEntity::ok)
                                            .onErrorMap(
                                                    IllegalArgumentException.class,
                                                    exception ->
                                                            new ResponseStatusException(
                                                                    HttpStatus.BAD_REQUEST,
                                                                    exception.getMessage()));
                                } finally {
                                    DataBufferUtils.release(buffer);
                                }
                            });
                });
    }

    @GetMapping("/documents")
    public Mono<ResponseEntity<List<Map<String, Object>>>> listDocuments(
            @RequestParam(required = false) String destination) {

        return Mono.fromCallable(() ->
                        knowledgeService.listDocuments(destination))
                .subscribeOn(Schedulers.boundedElastic())
                .map(ResponseEntity::ok);
    }

    @PatchMapping("/documents/{documentId}/deactivate")
    public Mono<ResponseEntity<Map<String, Object>>> deactivateDocument(
            @PathVariable Long documentId) {

        return Mono.fromCallable(() ->
                        knowledgeService.deactivateDocument(documentId))
                .subscribeOn(Schedulers.boundedElastic())
                .map(ResponseEntity::ok)
                .onErrorMap(
                        NoSuchElementException.class,
                        exception -> new ResponseStatusException(
                                HttpStatus.NOT_FOUND, exception.getMessage()));
    }
}