package com.tripwarroom.tripplanner.service;

import com.tripwarroom.tripplanner.entity.RefreshToken;
import com.tripwarroom.tripplanner.entity.User;
import com.tripwarroom.tripplanner.repository.RefreshTokenRepository;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.LocalDateTime;
import java.util.Base64;
import java.util.HexFormat;

@Service
public class RefreshTokenService {

    private static final SecureRandom RANDOM = new SecureRandom();
    private final RefreshTokenRepository repository;
    private final long expirationMs;

    public RefreshTokenService(
            RefreshTokenRepository repository,
            @Value("${jwt.refresh-expiration-ms:604800000}")
            long expirationMs) {

        if (expirationMs <= 0) {
            throw new IllegalArgumentException(
                    "Refresh token expiry must be positive");
        }

        this.repository = repository;
        this.expirationMs = expirationMs;
    }

    @Transactional
    public String issue(User user) {
        if (user == null || user.getId() == null) {
            throw new IllegalArgumentException(
                    "A persisted user is required");
        }

        String rawToken = generateOpaqueToken();

        repository.saveAndFlush(new RefreshToken(
                user,
                hash(rawToken),
                LocalDateTime.now().plusNanos(
                        expirationMs * 1_000_000L)));

        return rawToken;
    }

    @Transactional
    public RefreshResult rotate(String rawToken) {
        if (rawToken == null || rawToken.isBlank()) {
            throw new IllegalArgumentException("Invalid refresh token");
        }

        RefreshToken current = repository
                .findByTokenHashForUpdate(hash(rawToken))
                .orElseThrow(() ->
                        new IllegalArgumentException("Invalid refresh token"));

        LocalDateTime now = LocalDateTime.now();

        if (current.isRevoked()
                || !current.getExpiresAt().isAfter(now)) {
            throw new IllegalArgumentException(
                    "Refresh token is expired or already used");
        }

        // Revoke the old token before issuing its replacement.
        current.setRevoked(true);
        repository.saveAndFlush(current);

        String replacement = generateOpaqueToken();

        repository.saveAndFlush(new RefreshToken(
                current.getUser(),
                hash(replacement),
                now.plusNanos(expirationMs * 1_000_000L)));

        return new RefreshResult(current.getUser(), replacement);
    }

    @Transactional
    public void revoke(String rawToken) {
        if (rawToken == null || rawToken.isBlank()) {
            return;
        }

        repository.findByTokenHash(hash(rawToken)).ifPresent(token -> {
            if (!token.isRevoked()) {
                token.setRevoked(true);
                repository.save(token);
            }
        });
    }

    private String generateOpaqueToken() {
        byte[] bytes = new byte[48];
        RANDOM.nextBytes(bytes);
        return Base64.getUrlEncoder()
                .withoutPadding()
                .encodeToString(bytes);
    }

    private String hash(String rawToken) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256")
                    .digest(rawToken.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (Exception exception) {
            throw new IllegalStateException(
                    "Unable to hash refresh token", exception);
        }
    }

    public record RefreshResult(User user, String refreshToken) {
    }
}