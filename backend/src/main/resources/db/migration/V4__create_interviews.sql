CREATE TABLE interview_sessions (
    id                         UUID          NOT NULL,
    user_id                    UUID          NOT NULL,
    resume_id                  UUID,
    title                      VARCHAR(160)  NOT NULL,
    target_role                VARCHAR(120),
    status                     VARCHAR(24)   NOT NULL DEFAULT 'CREATED',
    target_question_count      SMALLINT      NOT NULL,
    max_followups_per_question SMALLINT      NOT NULL DEFAULT 1,
    max_total_followups        SMALLINT      NOT NULL DEFAULT 3,
    voice_enabled              BOOLEAN       NOT NULL DEFAULT FALSE,
    realtime_provider          VARCHAR(32)   NOT NULL DEFAULT 'mock',
    audio_retention_opt_in     BOOLEAN       NOT NULL DEFAULT FALSE,
    consent_record_id          UUID,
    overall_score              NUMERIC(4, 2),
    avg_relevance              NUMERIC(4, 2),
    avg_clarity                NUMERIC(4, 2),
    avg_structure              NUMERIC(4, 2),
    avg_length                 NUMERIC(4, 2),
    avg_resume_consistency     NUMERIC(4, 2),
    answered_count             SMALLINT      NOT NULL DEFAULT 0,
    report_status              VARCHAR(20)   NOT NULL DEFAULT 'NONE',
    report_json                JSONB,
    ai_provider                VARCHAR(40),
    started_at                 TIMESTAMPTZ,
    completed_at               TIMESTAMPTZ,
    created_at                 TIMESTAMPTZ   NOT NULL DEFAULT NOW(),
    updated_at                 TIMESTAMPTZ   NOT NULL DEFAULT NOW(),
    CONSTRAINT pk_interview_sessions PRIMARY KEY (id),
    CONSTRAINT fk_sessions_user FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE CASCADE,
    CONSTRAINT fk_sessions_resume FOREIGN KEY (resume_id) REFERENCES resumes (id) ON DELETE SET NULL,
    CONSTRAINT fk_sessions_consent FOREIGN KEY (consent_record_id) REFERENCES consent_records (id) ON DELETE SET NULL,
    CONSTRAINT chk_sessions_status CHECK (status IN ('CREATED', 'IN_PROGRESS', 'SCORING', 'COMPLETED', 'ABANDONED', 'FAILED')),
    CONSTRAINT chk_sessions_target_count CHECK (target_question_count BETWEEN 10 AND 12),
    CONSTRAINT chk_sessions_followups_per_q CHECK (max_followups_per_question BETWEEN 0 AND 2),
    CONSTRAINT chk_sessions_max_total_followups CHECK (max_total_followups BETWEEN 0 AND 4),
    CONSTRAINT chk_sessions_answered_count CHECK (answered_count BETWEEN 0 AND 12),
    CONSTRAINT chk_sessions_report_status CHECK (report_status IN ('NONE', 'PENDING', 'PROCESSING', 'COMPLETED', 'FAILED')),
    CONSTRAINT chk_sessions_scores CHECK (
        (overall_score IS NULL OR overall_score BETWEEN 1 AND 10)
        AND (avg_relevance IS NULL OR avg_relevance BETWEEN 1 AND 10)
        AND (avg_clarity IS NULL OR avg_clarity BETWEEN 1 AND 10)
        AND (avg_structure IS NULL OR avg_structure BETWEEN 1 AND 10)
        AND (avg_length IS NULL OR avg_length BETWEEN 1 AND 10)
        AND (avg_resume_consistency IS NULL OR avg_resume_consistency BETWEEN 1 AND 10)
    )
);

CREATE INDEX idx_sessions_user_created ON interview_sessions (user_id, created_at DESC);
CREATE INDEX idx_sessions_user_status ON interview_sessions (user_id, status);
CREATE INDEX idx_sessions_title_trgm ON interview_sessions USING GIN (title gin_trgm_ops);

CREATE TABLE interview_turns (
    id                UUID         NOT NULL,
    session_id        UUID         NOT NULL,
    user_id           UUID         NOT NULL,
    question_id       UUID,
    parent_turn_id    UUID,
    sequence_no       SMALLINT     NOT NULL,
    followup_depth    SMALLINT     NOT NULL DEFAULT 0,
    is_resume_based   BOOLEAN      NOT NULL DEFAULT FALSE,
    resume_ref_type   VARCHAR(16),
    resume_ref_label  VARCHAR(150),
    question_text     VARCHAR(800) NOT NULL,
    answer_text       TEXT,
    input_mode        VARCHAR(12),
    transcript_source VARCHAR(24),
    audio_storage_key VARCHAR(255),
    word_count        INT,
    duration_seconds  INT,
    status            VARCHAR(20)  NOT NULL DEFAULT 'PENDING',
    asked_at          TIMESTAMPTZ,
    answered_at       TIMESTAMPTZ,
    created_at        TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    CONSTRAINT pk_interview_turns PRIMARY KEY (id),
    CONSTRAINT fk_turns_session FOREIGN KEY (session_id) REFERENCES interview_sessions (id) ON DELETE CASCADE,
    CONSTRAINT fk_turns_user FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE CASCADE,
    CONSTRAINT fk_turns_question FOREIGN KEY (question_id) REFERENCES questions (id) ON DELETE SET NULL,
    CONSTRAINT fk_turns_parent FOREIGN KEY (parent_turn_id) REFERENCES interview_turns (id) ON DELETE CASCADE,
    CONSTRAINT uk_turns_session_seq UNIQUE (session_id, sequence_no),
    CONSTRAINT chk_turns_seq_cap CHECK (sequence_no BETWEEN 1 AND 12),
    CONSTRAINT chk_turns_followup_depth CHECK (followup_depth BETWEEN 0 AND 2),
    CONSTRAINT chk_turns_resume_ref_type CHECK (resume_ref_type IS NULL OR resume_ref_type IN ('SKILL', 'PROJECT', 'EXPERIENCE')),
    CONSTRAINT chk_turns_input_mode CHECK (input_mode IS NULL OR input_mode IN ('VOICE', 'TEXT')),
    CONSTRAINT chk_turns_transcript_source CHECK (transcript_source IS NULL OR transcript_source IN ('WEB_SPEECH', 'REALTIME_API', 'TYPED')),
    CONSTRAINT chk_turns_status CHECK (status IN ('PENDING', 'ASKED', 'ANSWERED', 'SKIPPED', 'EVALUATED')),
    CONSTRAINT chk_turns_word_count CHECK (word_count IS NULL OR word_count >= 0),
    CONSTRAINT chk_turns_duration CHECK (duration_seconds IS NULL OR duration_seconds >= 0)
);

CREATE INDEX idx_turns_parent ON interview_turns (parent_turn_id) WHERE parent_turn_id IS NOT NULL;
CREATE INDEX idx_turns_user_created ON interview_turns (user_id, created_at DESC);
