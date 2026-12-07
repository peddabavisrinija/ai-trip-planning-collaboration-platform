package com.tripwarroom.tripplanner.repository;

import com.tripwarroom.tripplanner.entity.ItemVote;
import com.tripwarroom.tripplanner.entity.ItemVoteId;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface ItemVoteRepository
        extends JpaRepository<ItemVote, ItemVoteId> {

    List<ItemVote> findByItineraryItem_Id(Long itemId);

    long countByItineraryItem_IdAndChoiceVenue_Id(
            Long itemId,
            Long venueId
    );
}
