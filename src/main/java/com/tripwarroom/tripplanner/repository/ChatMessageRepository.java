package com.tripwarroom.tripplanner.repository;

import com.tripwarroom.tripplanner.entity.ChatMessage;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

public interface ChatMessageRepository
        extends JpaRepository<ChatMessage, Long> {

    List<ChatMessage> findTop100ByTrip_IdOrderByCreatedAtAsc(Long tripId);
}