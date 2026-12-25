package com.interviewcoach.auth.repository;

import com.interviewcoach.auth.domain.EmailToken;
import com.interviewcoach.auth.domain.EmailTokenPurpose;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface EmailTokenRepository extends JpaRepository<EmailToken, UUID> {

    Optional<EmailToken> findByTokenHashAndPurpose(String tokenHash, EmailTokenPurpose purpose);

    @Modifying
    @Query("""
            UPDATE EmailToken t
               SET t.usedAt = :now
             WHERE t.userId = :userId
               AND t.purpose = :purpose
               AND t.usedAt IS NULL
            """)
    int invalidateActiveTokens(
            @Param("userId") UUID userId,
            @Param("purpose") EmailTokenPurpose purpose,
            @Param("now") Instant now
    );
}
