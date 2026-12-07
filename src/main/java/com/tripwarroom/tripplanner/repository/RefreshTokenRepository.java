package com.tripwarroom.tripplanner.repository;
import org.springframework.data.jpa.repository.EntityGraph;

import com.tripwarroom.tripplanner.entity.RefreshToken;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;

public interface RefreshTokenRepository
        extends JpaRepository<RefreshToken, Long> {

    Optional<RefreshToken> findByTokenHash(String tokenHash);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT r FROM RefreshToken r WHERE r.tokenHash = :hash")
    @EntityGraph(attributePaths = "user")
    Optional<RefreshToken> findByTokenHashForUpdate(
            @Param("hash") String hash);
}
