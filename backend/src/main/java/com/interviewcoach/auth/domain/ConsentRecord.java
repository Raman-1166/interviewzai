package com.interviewcoach.auth.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "consent_records")
public class ConsentRecord {

    @Id
    private UUID id;

    @Column(name = "user_id", nullable = false)
    private UUID userId;

    @Enumerated(EnumType.STRING)
    @Column(name = "consent_type", nullable = false, length = 40)
    private ConsentType consentType;

    @Column(name = "consent_version", nullable = false, length = 20)
    private String consentVersion;

    @Column(nullable = false)
    private boolean granted;

    @Column(name = "granted_at", nullable = false)
    private Instant grantedAt;

    @Column(name = "revoked_at")
    private Instant revokedAt;

    protected ConsentRecord() {
    }

    public ConsentRecord(UUID id, UUID userId, ConsentType consentType, String consentVersion, boolean granted, Instant now) {
        this.id = id;
        this.userId = userId;
        this.consentType = consentType;
        this.consentVersion = consentVersion;
        this.granted = granted;
        this.grantedAt = now;
        this.revokedAt = granted ? null : now;
    }

    public UUID getId() {
        return id;
    }

    public UUID getUserId() {
        return userId;
    }

    public ConsentType getConsentType() {
        return consentType;
    }

    public String getConsentVersion() {
        return consentVersion;
    }

    public boolean isGranted() {
        return granted;
    }

    public Instant getGrantedAt() {
        return grantedAt;
    }

    public Instant getRevokedAt() {
        return revokedAt;
    }
}
