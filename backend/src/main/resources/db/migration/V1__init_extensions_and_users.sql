CREATE EXTENSION IF NOT EXISTS pg_trgm;

CREATE TABLE users (
    id                 UUID         NOT NULL,
    email              VARCHAR(255) NOT NULL,
    password_hash      VARCHAR(255) NOT NULL,
    display_name       VARCHAR(100) NOT NULL,
    role               VARCHAR(20)  NOT NULL DEFAULT 'USER',
    email_verified     BOOLEAN      NOT NULL DEFAULT FALSE,
    email_verified_at  TIMESTAMPTZ,
    token_version      INT          NOT NULL DEFAULT 0,
    failed_login_count SMALLINT     NOT NULL DEFAULT 0,
    locked_until       TIMESTAMPTZ,
    created_at         TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    updated_at         TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    CONSTRAINT pk_users PRIMARY KEY (id),
    CONSTRAINT chk_users_role CHECK (role IN ('USER', 'ADMIN')),
    CONSTRAINT chk_users_token_version CHECK (token_version >= 0),
    CONSTRAINT chk_users_failed_logins CHECK (failed_login_count >= 0)
);

CREATE UNIQUE INDEX ux_users_email_lower ON users (LOWER(email));

CREATE TABLE email_tokens (
    id         UUID        NOT NULL,
    user_id    UUID        NOT NULL,
    purpose    VARCHAR(24) NOT NULL,
    token_hash CHAR(64)    NOT NULL,
    expires_at TIMESTAMPTZ NOT NULL,
    used_at    TIMESTAMPTZ,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT pk_email_tokens PRIMARY KEY (id),
    CONSTRAINT fk_email_tokens_user FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE CASCADE,
    CONSTRAINT uk_email_tokens_hash UNIQUE (token_hash),
    CONSTRAINT chk_email_tokens_purpose CHECK (purpose IN ('EMAIL_VERIFY', 'PASSWORD_RESET'))
);

CREATE INDEX idx_email_tokens_active ON email_tokens (user_id, purpose) WHERE used_at IS NULL;
CREATE INDEX idx_email_tokens_expires ON email_tokens (expires_at);

CREATE TABLE refresh_sessions (
    id              UUID        NOT NULL,
    user_id         UUID        NOT NULL,
    family_id       UUID        NOT NULL,
    token_hash      CHAR(64)    NOT NULL,
    user_agent_hash CHAR(64),
    expires_at      TIMESTAMPTZ NOT NULL,
    revoked_at      TIMESTAMPTZ,
    replaced_by_id  UUID,
    created_at      TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT pk_refresh_sessions PRIMARY KEY (id),
    CONSTRAINT fk_refresh_sessions_user FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE CASCADE,
    CONSTRAINT fk_refresh_sessions_replaced_by FOREIGN KEY (replaced_by_id) REFERENCES refresh_sessions (id) ON DELETE SET NULL,
    CONSTRAINT uk_refresh_sessions_hash UNIQUE (token_hash)
);

CREATE INDEX idx_refresh_sessions_user_active ON refresh_sessions (user_id) WHERE revoked_at IS NULL;
CREATE INDEX idx_refresh_sessions_family ON refresh_sessions (family_id);
CREATE INDEX idx_refresh_sessions_expires ON refresh_sessions (expires_at);

CREATE TABLE consent_records (
    id              UUID        NOT NULL,
    user_id         UUID        NOT NULL,
    consent_type    VARCHAR(40) NOT NULL,
    consent_version VARCHAR(20) NOT NULL,
    granted         BOOLEAN     NOT NULL,
    granted_at      TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    revoked_at      TIMESTAMPTZ,
    CONSTRAINT pk_consent_records PRIMARY KEY (id),
    CONSTRAINT fk_consent_records_user FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE CASCADE,
    CONSTRAINT chk_consent_type CHECK (consent_type IN ('VOICE_RECORDING', 'BROWSER_SPEECH_DISCLOSURE', 'AI_EVALUATION', 'RESUME_PROCESSING'))
);

CREATE INDEX idx_consent_records_user_type ON consent_records (user_id, consent_type, granted_at DESC);
