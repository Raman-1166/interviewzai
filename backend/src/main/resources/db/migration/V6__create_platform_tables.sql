CREATE TABLE idempotency_keys (
    id              UUID         NOT NULL,
    user_id         UUID         NOT NULL,
    scope           VARCHAR(48)  NOT NULL,
    idempotency_key VARCHAR(128) NOT NULL,
    request_hash    CHAR(64)     NOT NULL,
    status          VARCHAR(16)  NOT NULL,
    http_status     SMALLINT,
    response_body   JSONB,
    expires_at      TIMESTAMPTZ  NOT NULL,
    created_at      TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    updated_at      TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    CONSTRAINT pk_idempotency_keys PRIMARY KEY (id),
    CONSTRAINT fk_idempotency_user FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE CASCADE,
    CONSTRAINT uk_idempotency_user_scope_key UNIQUE (user_id, scope, idempotency_key),
    CONSTRAINT chk_idempotency_scope CHECK (scope IN ('INTERVIEW_ANSWER', 'TRAINING_ATTEMPT', 'PAYMENT_CHECKOUT')),
    CONSTRAINT chk_idempotency_status CHECK (status IN ('IN_PROGRESS', 'COMPLETED', 'FAILED'))
);

CREATE INDEX idx_idempotency_expires ON idempotency_keys (expires_at);

CREATE TABLE background_jobs (
    id                UUID          NOT NULL,
    user_id           UUID,
    job_type          VARCHAR(40)   NOT NULL,
    resource_id       UUID,
    payload           JSONB         NOT NULL DEFAULT '{}'::jsonb,
    status            VARCHAR(20)   NOT NULL DEFAULT 'PENDING',
    attempt_count     SMALLINT      NOT NULL DEFAULT 0,
    max_attempts      SMALLINT      NOT NULL DEFAULT 3,
    last_error        VARCHAR(1000),
    stream_message_id VARCHAR(64),
    run_after         TIMESTAMPTZ   NOT NULL DEFAULT NOW(),
    locked_at         TIMESTAMPTZ,
    worker_id         VARCHAR(80),
    completed_at      TIMESTAMPTZ,
    created_at        TIMESTAMPTZ   NOT NULL DEFAULT NOW(),
    updated_at        TIMESTAMPTZ   NOT NULL DEFAULT NOW(),
    CONSTRAINT pk_background_jobs PRIMARY KEY (id),
    CONSTRAINT fk_jobs_user FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE CASCADE,
    CONSTRAINT chk_jobs_type CHECK (job_type IN ('RESUME_PARSE', 'SESSION_REPORT', 'STORAGE_CLEANUP', 'ACCOUNT_DELETION_CLEANUP')),
    CONSTRAINT chk_jobs_status CHECK (status IN ('PENDING', 'QUEUED', 'PROCESSING', 'COMPLETED', 'FAILED', 'DEAD_LETTER')),
    CONSTRAINT chk_jobs_attempts CHECK (attempt_count >= 0 AND max_attempts >= 1)
);

CREATE INDEX idx_jobs_ready ON background_jobs (status, run_after) WHERE status IN ('PENDING', 'FAILED');
CREATE INDEX idx_jobs_resource ON background_jobs (job_type, resource_id);

CREATE TABLE admin_audit_logs (
    id            UUID        NOT NULL,
    actor_user_id UUID,
    action        VARCHAR(60) NOT NULL,
    entity_type   VARCHAR(40) NOT NULL,
    entity_id     UUID,
    metadata      JSONB       NOT NULL DEFAULT '{}'::jsonb,
    created_at    TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT pk_admin_audit_logs PRIMARY KEY (id),
    CONSTRAINT fk_audit_actor FOREIGN KEY (actor_user_id) REFERENCES users (id) ON DELETE SET NULL
);

CREATE INDEX idx_audit_created ON admin_audit_logs (created_at DESC);
CREATE INDEX idx_audit_actor ON admin_audit_logs (actor_user_id, created_at DESC);
