package com.tripwarroom.tripplanner.repository;

import com.tripwarroom.tripplanner.entity.VoteSession;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.query.Param;
import java.time.LocalDateTime;
import java.util.*;

public interface VoteSessionRepository extends JpaRepository<VoteSession, Long> {
    Optional<VoteSession> findByItineraryItem_Id(Long itemId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT v FROM VoteSession v WHERE v.id = :id")
    Optional<VoteSession> findByIdForUpdate(@Param("id") Long id);

    List<VoteSession> findByStatusAndClosesAtLessThanEqual(
        VoteSession.Status status, LocalDateTime now);
}
