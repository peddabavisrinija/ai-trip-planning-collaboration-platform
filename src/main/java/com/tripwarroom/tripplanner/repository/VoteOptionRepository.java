package com.tripwarroom.tripplanner.repository;

import com.tripwarroom.tripplanner.entity.VoteOption;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

public interface VoteOptionRepository extends JpaRepository<VoteOption, Long> {
    List<VoteOption> findByVoteSession_Id(Long sessionId);

    boolean existsByVoteSession_IdAndVenue_Id(Long sessionId, Long venueId);
}
