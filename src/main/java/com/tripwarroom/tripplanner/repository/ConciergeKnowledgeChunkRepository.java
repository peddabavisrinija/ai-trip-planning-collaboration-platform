package com.tripwarroom.tripplanner.repository;

import com.tripwarroom.tripplanner.entity.ConciergeKnowledgeChunk;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

public interface ConciergeKnowledgeChunkRepository
        extends JpaRepository<ConciergeKnowledgeChunk, Long> {

    List<ConciergeKnowledgeChunk>
        findTop100ByActiveTrueAndDocument_ActiveTrueAndDocument_DestinationIgnoreCaseOrderByIdDesc(
                String destination);

    List<ConciergeKnowledgeChunk> findByDocument_Id(Long documentId);
}