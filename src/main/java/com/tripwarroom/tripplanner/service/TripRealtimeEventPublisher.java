package com.tripwarroom.tripplanner.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.tripwarroom.tripplanner.service.TripRealtimeHub;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.util.LinkedHashMap;
import java.util.Map;

@Component
public class TripRealtimeEventPublisher {

    private static final Logger log =
            LoggerFactory.getLogger(TripRealtimeEventPublisher.class);

    private final TripRealtimeHub realtimeHub;
    private final ObjectMapper objectMapper;

    public TripRealtimeEventPublisher(
            TripRealtimeHub realtimeHub,
            ObjectMapper objectMapper) {
        this.realtimeHub = realtimeHub;
        this.objectMapper = objectMapper;
    }

    public void publishAfterCommit(
            Long tripId,
            String event,
            Object payload) {

        Runnable publication = () -> publishNow(tripId, event, payload);

        if (TransactionSynchronizationManager.isSynchronizationActive()
                && TransactionSynchronizationManager.isActualTransactionActive()) {

            TransactionSynchronizationManager.registerSynchronization(
                    new TransactionSynchronization() {
                        @Override
                        public void afterCommit() {
                            publication.run();
                        }
                    }
            );
        } else {
            publication.run();
        }
    }

    public void publishRawAfterCommit(
            Long tripId,
            String eventJson) {

        Runnable publication = () ->
                realtimeHub.publish(tripId, eventJson);

        if (TransactionSynchronizationManager.isSynchronizationActive()
                && TransactionSynchronizationManager.isActualTransactionActive()) {

            TransactionSynchronizationManager.registerSynchronization(
                    new TransactionSynchronization() {
                        @Override
                        public void afterCommit() {
                            publication.run();
                        }
                    }
            );
        } else {
            publication.run();
        }
    }
    public void publishNow(
            Long tripId,
            String event,
            Object payload) {

        if (tripId == null || event == null || event.isBlank()) {
            return;
        }

        Map<String, Object> envelope = new LinkedHashMap<>();
        envelope.put("event", event);
        envelope.put("tripId", tripId);
        envelope.put("payload", payload);
        envelope.put("ts", System.currentTimeMillis());

        try {
            String eventJson = objectMapper.writeValueAsString(envelope);
            log.info("Publishing realtime event {} for trip {}", event, tripId);
            realtimeHub.publish(tripId, eventJson);
        } catch (JsonProcessingException exception) {
            log.error(
                    "Could not serialize realtime event {} for trip {}",
                    event,
                    tripId
            );
        }
    }
}
