package com.tripwarroom.tripplanner.repository;

import com.tripwarroom.tripplanner.entity.ChatReaction;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface ChatReactionRepository
        extends JpaRepository<ChatReaction, Long> {

    Optional<ChatReaction> findByMessage_IdAndUser_Id(
            Long messageId, Long userId);

    List<ChatReaction> findByMessage_Id(Long messageId);

    List<ChatReaction> findByMessage_IdIn(
            Collection<Long> messageIds);
}