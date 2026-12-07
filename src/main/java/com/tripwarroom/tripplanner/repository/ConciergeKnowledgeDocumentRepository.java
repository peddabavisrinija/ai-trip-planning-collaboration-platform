package com.tripwarroom.tripplanner.repository;

import com.tripwarroom.tripplanner.entity.ConciergeKnowledgeDocument;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.Optional;

public interface ConciergeKnowledgeDocumentRepository
        extends JpaRepository<ConciergeKnowledgeDocument, Long> {

    Optional<ConciergeKnowledgeDocument>
        findByContentSha256AndDestinationIgnoreCaseAndActiveTrue(
                String contentSha256, String destination);

    java.util.List<ConciergeKnowledgeDocument> findAllByOrderByCreatedAtDesc();

    java.util.List<ConciergeKnowledgeDocument>
        findByDestinationIgnoreCaseOrderByCreatedAtDesc(String destination);
}