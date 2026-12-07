package com.tripwarroom.tripplanner.entity;

import jakarta.persistence.*;
import java.time.LocalDateTime;

@Entity
@Table(name = "concierge_knowledge_chunks",
       indexes = {
           @Index(name = "idx_knowledge_chunk_document",
                  columnList = "document_id"),
           @Index(name = "idx_knowledge_chunk_active",
                  columnList = "active")
       })
public class ConciergeKnowledgeChunk {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "document_id", nullable = false)
    private ConciergeKnowledgeDocument document;

    @Column(name = "chunk_index", nullable = false)
    private int chunkIndex;

    @Column(nullable = false, length = 4000)
    private String content;

    @Column(nullable = false)
    private boolean active = true;

    @Column(name = "created_at", nullable = false)
    private LocalDateTime createdAt;

    protected ConciergeKnowledgeChunk() {
    }

    public ConciergeKnowledgeChunk(
            ConciergeKnowledgeDocument document,
            int chunkIndex,
            String content) {
        this.document = document;
        this.chunkIndex = chunkIndex;
        this.content = content;
        this.active = true;
        this.createdAt = LocalDateTime.now();
    }

    public Long getId() { return id; }
    public ConciergeKnowledgeDocument getDocument() { return document; }
    public int getChunkIndex() { return chunkIndex; }
    public String getContent() { return content; }
    public boolean isActive() { return active; }

    public void deactivate() { this.active = false; }
}