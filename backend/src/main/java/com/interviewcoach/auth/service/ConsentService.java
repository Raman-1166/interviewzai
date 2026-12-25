package com.interviewcoach.auth.service;

import com.interviewcoach.auth.domain.ConsentRecord;
import com.interviewcoach.auth.domain.ConsentType;
import com.interviewcoach.auth.dto.AuthDtos;
import com.interviewcoach.auth.repository.ConsentRecordRepository;
import com.interviewcoach.common.id.UuidV7;
import java.time.Clock;
import java.time.Instant;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ConsentService {

    private final ConsentRecordRepository consentRepository;
    private final Clock clock;

    public ConsentService(ConsentRecordRepository consentRepository, Clock clock) {
        this.consentRepository = consentRepository;
        this.clock = clock;
    }

    @Transactional
    public List<AuthDtos.ConsentStatusDto> recordConsents(UUID userId, List<AuthDtos.ConsentItemRequest> items) {
        Instant now = clock.instant();
        for (AuthDtos.ConsentItemRequest item : items) {
            ConsentRecord record = new ConsentRecord(
                    UuidV7.generate(),
                    userId,
                    item.consentType(),
                    item.consentVersion().trim(),
                    item.granted(),
                    now
            );
            consentRepository.save(record);
        }
        return getLatestConsents(userId);
    }

    @Transactional(readOnly = true)
    public List<AuthDtos.ConsentStatusDto> getLatestConsents(UUID userId) {
        List<ConsentRecord> records = consentRepository.findByUserIdOrderByGrantedAtDesc(userId);
        Map<ConsentType, AuthDtos.ConsentStatusDto> latest = new LinkedHashMap<>();
        for (ConsentRecord record : records) {
            latest.putIfAbsent(record.getConsentType(), new AuthDtos.ConsentStatusDto(
                    record.getConsentType(),
                    record.getConsentVersion(),
                    record.isGranted(),
                    record.getGrantedAt(),
                    record.getRevokedAt()
            ));
        }
        return latest.values().stream()
                .sorted(Comparator.comparing(s -> s.consentType().name()))
                .toList();
    }

    @Transactional(readOnly = true)
    public boolean hasActiveConsent(UUID userId, ConsentType consentType) {
        return consentRepository.findFirstByUserIdAndConsentTypeOrderByGrantedAtDesc(userId, consentType)
                .map(ConsentRecord::isGranted)
                .orElse(false);
    }
}
