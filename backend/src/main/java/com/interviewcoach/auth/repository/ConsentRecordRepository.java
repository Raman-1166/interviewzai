package com.interviewcoach.auth.repository;

import com.interviewcoach.auth.domain.ConsentRecord;
import com.interviewcoach.auth.domain.ConsentType;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ConsentRecordRepository extends JpaRepository<ConsentRecord, UUID> {

    List<ConsentRecord> findByUserIdOrderByGrantedAtDesc(UUID userId);

    Optional<ConsentRecord> findFirstByUserIdAndConsentTypeOrderByGrantedAtDesc(UUID userId, ConsentType consentType);
}
