package com.tripwarroom.tripplanner.service;

import com.tripwarroom.tripplanner.dto.ConciergeAnswerResponse;
import com.tripwarroom.tripplanner.entity.ConciergeKnowledgeChunk;
import com.tripwarroom.tripplanner.entity.ConciergeKnowledgeDocument;
import com.tripwarroom.tripplanner.repository.ConciergeKnowledgeChunkRepository;
import com.tripwarroom.tripplanner.repository.ConciergeKnowledgeDocumentRepository;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.*;
import java.util.stream.Collectors;

@Service
public class ConciergeKnowledgeService {

    private static final int MAX_FILE_BYTES = 2 * 1024 * 1024;
    private static final int CHUNK_SIZE = 1200;
    private static final int CHUNK_OVERLAP = 150;
    private static final int MAX_RESULTS = 5;

    private static final Set<String> STOP_WORDS = Set.of(
            "the", "and", "are", "for", "what", "which", "where",
            "when", "who", "how", "can", "could", "would", "should",
            "is", "was", "were", "with", "from", "that", "this",
            "there", "near", "please", "tell", "about", "show",
            "find", "recommend", "any", "some", "options", "under",
            "below", "less", "than", "in", "at", "to", "me"
    );

    private final ConciergeKnowledgeDocumentRepository documentRepository;
    private final ConciergeKnowledgeChunkRepository chunkRepository;

    public ConciergeKnowledgeService(
            ConciergeKnowledgeDocumentRepository documentRepository,
            ConciergeKnowledgeChunkRepository chunkRepository) {
        this.documentRepository = documentRepository;
        this.chunkRepository = chunkRepository;
    }

    @Transactional
    public Map<String, Object> ingest(
            byte[] bytes,
            String filename,
            String title,
            String destination,
            String uploaderEmail) {

        if (bytes == null || bytes.length == 0) {
            throw new IllegalArgumentException("Document is empty");
        }

        if (bytes.length > MAX_FILE_BYTES) {
            throw new IllegalArgumentException(
                    "Document exceeds the 2 MB limit");
        }

        if (filename == null
                || !(filename.toLowerCase(Locale.ROOT).endsWith(".txt")
                || filename.toLowerCase(Locale.ROOT).endsWith(".md"))) {
            throw new IllegalArgumentException(
                    "Only .txt and .md documents are supported");
        }

        requireText(title, "Document title", 200);
        requireText(destination, "Destination", 120);
        requireText(uploaderEmail, "Uploader identity", 150);

        String safeTitle = title.trim();
        String safeDestination = destination.trim();
        String safeFilename = filename.replace("\\", "/");
        safeFilename = safeFilename.substring(
                safeFilename.lastIndexOf('/') + 1);

        String content = decodeUtf8(bytes)
                .replace("\r\n", "\n")
                .replace('\r', '\n')
                .trim();

        if (content.isBlank()) {
            throw new IllegalArgumentException(
                    "Document contains no readable text");
        }

        if (content.length() > 1_000_000) {
            throw new IllegalArgumentException(
                    "Document text exceeds the supported length");
        }

        String hash = sha256(bytes);

        if (documentRepository
                .findByContentSha256AndDestinationIgnoreCaseAndActiveTrue(
                        hash, safeDestination).isPresent()) {
            throw new IllegalArgumentException(
                    "This document is already uploaded for this destination");
        }

        ConciergeKnowledgeDocument document =
                documentRepository.saveAndFlush(
                        new ConciergeKnowledgeDocument(
                                safeTitle,
                                safeFilename,
                                safeDestination,
                                hash,
                                uploaderEmail.trim()));

        List<String> chunks = splitIntoChunks(content);

        List<ConciergeKnowledgeChunk> entities = new ArrayList<>();

        for (int i = 0; i < chunks.size(); i++) {
            entities.add(new ConciergeKnowledgeChunk(
                    document, i, chunks.get(i)));
        }

        chunkRepository.saveAll(entities);

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("documentId", document.getId());
        result.put("title", document.getTitle());
        result.put("destination", document.getDestination());
        result.put("filename", document.getOriginalFilename());
        result.put("chunkCount", chunks.size());
        result.put("status", "INGESTED");
        return result;
    }

    @Transactional(readOnly = true)
    public List<Map<String, Object>> listDocuments(String destination) {
        List<ConciergeKnowledgeDocument> documents =
                destination == null || destination.isBlank()
                        ? documentRepository.findAllByOrderByCreatedAtDesc()
                        : documentRepository.findByDestinationIgnoreCaseOrderByCreatedAtDesc(
                                destination.trim());

        return documents.stream().map(document -> {
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("documentId", document.getId());
            item.put("title", document.getTitle());
            item.put("destination", document.getDestination());
            item.put("filename", document.getOriginalFilename());
            item.put("uploadedBy", document.getUploadedBy());
            item.put("active", document.isActive());
            item.put("createdAt", document.getCreatedAt());
            return item;
        }).toList();
    }

    @Transactional
    public Map<String, Object> deactivateDocument(Long documentId) {
        ConciergeKnowledgeDocument document =
                documentRepository.findById(documentId)
                        .orElseThrow(() -> new NoSuchElementException(
                                "Knowledge document not found: " + documentId));

        document.deactivate();

        List<ConciergeKnowledgeChunk> chunks =
                chunkRepository.findByDocument_Id(documentId);

        chunks.forEach(ConciergeKnowledgeChunk::deactivate);

        documentRepository.save(document);
        chunkRepository.saveAll(chunks);

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("documentId", document.getId());
        result.put("title", document.getTitle());
        result.put("destination", document.getDestination());
        result.put("active", false);
        result.put("deactivatedChunks", chunks.size());
        result.put("status", "DEACTIVATED");
        return result;
    }
    @Transactional(readOnly = true)
    public List<ConciergeAnswerResponse.Citation> retrieve(
            String destination, String question) {

        if (destination == null || destination.isBlank()
                || question == null || question.isBlank()) {
            return List.of();
        }

        List<String> terms = Arrays.stream(
                        question.toLowerCase(Locale.ROOT)
                                .replaceAll("[^a-z0-9 ]", " ")
                                .trim()
                                .split("\\s+"))
                .map(String::trim)
                .filter(term -> term.length() > 2)
                .filter(term -> !STOP_WORDS.contains(term))
                .distinct()
                .toList();

        if (terms.isEmpty()) {
            return List.of();
        }

        List<ConciergeKnowledgeChunk> candidates =
                chunkRepository
                        .findTop100ByActiveTrueAndDocument_ActiveTrueAndDocument_DestinationIgnoreCaseOrderByIdDesc(
                                destination.trim());

        return candidates.stream()
                .map(chunk -> new ScoredChunk(
                        chunk, score(chunk, terms)))
                .filter(item -> item.score > 0)
                .sorted(Comparator.comparingInt(
                        (ScoredChunk item) -> item.score).reversed()
                        .thenComparing(item -> item.chunk.getId()))
                .limit(MAX_RESULTS)
                .map(item -> toCitation(item.chunk))
                .toList();
    }

    private int score(
            ConciergeKnowledgeChunk chunk, List<String> terms) {

        String content = chunk.getContent().toLowerCase(Locale.ROOT);
        String title = chunk.getDocument().getTitle()
                .toLowerCase(Locale.ROOT);

        int score = 0;

        for (String term : terms) {
            if (title.contains(term)) {
                score += 4;
            }
            if (content.contains(term)) {
                score += 2;
            }
        }

        return score;
    }

    private ConciergeAnswerResponse.Citation toCitation(
            ConciergeKnowledgeChunk chunk) {

        ConciergeKnowledgeDocument document = chunk.getDocument();

        String sourceId = "knowledge_document:"
                + document.getId() + ":" + chunk.getChunkIndex();

        return new ConciergeAnswerResponse.Citation(
                null,
                document.getTitle(),
                document.getDestination(),
                null,
                null,
                null,
                null,
                null,
                null,
                Set.of(),
                chunk.getContent(),
                List.of("title", "destination", "content", "chunkIndex"),
                "postgresql_knowledge_document",
                document.getOriginalFilename()
                        + " (chunk " + (chunk.getChunkIndex() + 1) + ")",
                sourceId);
    }

    private List<String> splitIntoChunks(String content) {
        List<String> chunks = new ArrayList<>();

        int start = 0;

        while (start < content.length()) {
            int end = Math.min(start + CHUNK_SIZE, content.length());

            if (end < content.length()) {
                int boundary = content.lastIndexOf(' ', end);
                int paragraphBoundary = content.lastIndexOf("\n\n", end);

                if (paragraphBoundary > start + CHUNK_SIZE / 2) {
                    end = paragraphBoundary;
                } else if (boundary > start + CHUNK_SIZE / 2) {
                    end = boundary;
                }
            }

            String part = content.substring(start, end).trim();

            if (!part.isBlank()) {
                chunks.add(part);
            }

            if (end >= content.length()) {
                break;
            }

            start = Math.max(start + 1, end - CHUNK_OVERLAP);
        }

        return chunks;
    }

    private String decodeUtf8(byte[] bytes) {
        try {
            return StandardCharsets.UTF_8.newDecoder()
                    .onMalformedInput(CodingErrorAction.REPORT)
                    .onUnmappableCharacter(CodingErrorAction.REPORT)
                    .decode(ByteBuffer.wrap(bytes))
                    .toString();
        } catch (CharacterCodingException exception) {
            throw new IllegalArgumentException(
                    "Document must use valid UTF-8 encoding");
        }
    }

    private String sha256(byte[] bytes) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256")
                    .digest(bytes);

            StringBuilder result = new StringBuilder();

            for (byte value : digest) {
                result.append(String.format("%02x", value));
            }

            return result.toString();
        } catch (Exception exception) {
            throw new IllegalStateException(
                    "Could not calculate document fingerprint", exception);
        }
    }

    private void requireText(
            String value, String field, int maximumLength) {
        if (value == null || value.isBlank()
                || value.trim().length() > maximumLength) {
            throw new IllegalArgumentException(
                    field + " is required and must not exceed "
                            + maximumLength + " characters");
        }
    }

    private static class ScoredChunk {
        private final ConciergeKnowledgeChunk chunk;
        private final int score;

        private ScoredChunk(
                ConciergeKnowledgeChunk chunk, int score) {
            this.chunk = chunk;
            this.score = score;
        }
    }
}