package com.tripwarroom.tripplanner.entity;

import jakarta.persistence.*;
import java.time.LocalDateTime;

@Entity
@Table(name = "concierge_knowledge_documents",
       indexes = {
           @Index(name = "idx_knowledge_destination",
                  columnList = "destination"),
           @Index(name = "idx_knowledge_hash",
                  columnList = "content_sha256")
       })
public class ConciergeKnowledgeDocument {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 200)
    private String title;

    @Column(name = "original_filename", nullable = false, length = 255)
    private String originalFilename;

    @Column(nullable = false, length = 120)
    private String destination;

    @Column(name = "content_sha256", nullable = false, length = 64)
    private String contentSha256;

    @Column(name = "uploaded_by", nullable = false, length = 150)
    private String uploadedBy;

    @Column(nullable = false)
    private boolean active = true;

    @Column(name = "created_at", nullable = false)
    private LocalDateTime createdAt;

    protected ConciergeKnowledgeDocument() {
    }

    public ConciergeKnowledgeDocument(
            String title,
            String originalFilename,
            String destination,
            String contentSha256,
            String uploadedBy) {
        this.title = title;
        this.originalFilename = originalFilename;
        this.destination = destination;
        this.contentSha256 = contentSha256;
        this.uploadedBy = uploadedBy;
        this.active = true;
        this.createdAt = LocalDateTime.now();
    }

    public Long getId() { return id; }
    public String getTitle() { return title; }
    public String getOriginalFilename() { return originalFilename; }
    public String getDestination() { return destination; }
    public String getContentSha256() { return contentSha256; }
    public String getUploadedBy() { return uploadedBy; }
    public boolean isActive() { return active; }
    public LocalDateTime getCreatedAt() { return createdAt; }

    public void deactivate() {
        this.active = false;
    }
}