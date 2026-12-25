CREATE TABLE practice_attempts (
    id                  UUID         NOT NULL,
    user_id             UUID         NOT NULL,
    question_id         UUID,
    question_text       VARCHAR(800) NOT NULL,
    resume_id           UUID,
    source_turn_id      UUID,
    retry_of_attempt_id UUID,
    attempt_number      INT          NOT NULL DEFAULT 1,
    answer_text         TEXT         NOT NULL,
    input_mode          VARCHAR(12)  NOT NULL DEFAULT 'TEXT',
    word_count          INT          NOT NULL,
    duration_seconds    INT,
    created_at          TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    CONSTRAINT pk_practice_attempts PRIMARY KEY (id),
    CONSTRAINT fk_attempts_user FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE CASCADE,
    CONSTRAINT fk_attempts_question FOREIGN KEY (question_id) REFERENCES questions (id) ON DELETE SET NULL,
    CONSTRAINT fk_attempts_resume FOREIGN KEY (resume_id) REFERENCES resumes (id) ON DELETE SET NULL,
    CONSTRAINT fk_attempts_source_turn FOREIGN KEY (source_turn_id) REFERENCES interview_turns (id) ON DELETE SET NULL,
    CONSTRAINT fk_attempts_retry_of FOREIGN KEY (retry_of_attempt_id) REFERENCES practice_attempts (id) ON DELETE SET NULL,
    CONSTRAINT chk_attempts_number CHECK (attempt_number >= 1),
    CONSTRAINT chk_attempts_input_mode CHECK (input_mode IN ('VOICE', 'TEXT')),
    CONSTRAINT chk_attempts_word_count CHECK (word_count >= 0),
    CONSTRAINT chk_attempts_duration CHECK (duration_seconds IS NULL OR duration_seconds >= 0)
);

CREATE INDEX idx_attempts_user_question ON practice_attempts (user_id, question_id, attempt_number DESC);
CREATE INDEX idx_attempts_user_created ON practice_attempts (user_id, created_at DESC);
CREATE INDEX idx_attempts_retry_of ON practice_attempts (retry_of_attempt_id) WHERE retry_of_attempt_id IS NOT NULL;

-- FKs point TO interview_turns and practice_attempts with ON DELETE CASCADE so deleting an
-- interview session, a practice attempt, or a user account always removes linked evaluations.
CREATE TABLE answer_evaluations (
    id                       UUID          NOT NULL,
    user_id                  UUID          NOT NULL,
    turn_id                  UUID,
    attempt_id               UUID,
    relevance_score          SMALLINT      NOT NULL,
    clarity_score            SMALLINT      NOT NULL,
    structure_score          SMALLINT      NOT NULL,
    length_score             SMALLINT      NOT NULL,
    resume_consistency_score SMALLINT,
    overall_score            NUMERIC(4, 2) NOT NULL,
    is_demo_score            BOOLEAN       NOT NULL DEFAULT FALSE,
    strengths                JSONB         NOT NULL DEFAULT '[]'::jsonb,
    improvement_tips         JSONB         NOT NULL DEFAULT '[]'::jsonb,
    missing_star_parts       JSONB         NOT NULL DEFAULT '[]'::jsonb,
    consistency_notes        TEXT,
    better_answer            TEXT          NOT NULL,
    ai_provider              VARCHAR(40)   NOT NULL,
    ai_model                 VARCHAR(80),
    prompt_version           VARCHAR(20)   NOT NULL DEFAULT 'v1',
    latency_ms               INT,
    created_at               TIMESTAMPTZ   NOT NULL DEFAULT NOW(),
    CONSTRAINT pk_answer_evaluations PRIMARY KEY (id),
    CONSTRAINT fk_evaluations_user FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE CASCADE,
    CONSTRAINT fk_evaluations_turn FOREIGN KEY (turn_id) REFERENCES interview_turns (id) ON DELETE CASCADE,
    CONSTRAINT fk_evaluations_attempt FOREIGN KEY (attempt_id) REFERENCES practice_attempts (id) ON DELETE CASCADE,
    CONSTRAINT uk_evaluations_turn UNIQUE (turn_id),
    CONSTRAINT uk_evaluations_attempt UNIQUE (attempt_id),
    CONSTRAINT chk_evaluations_exactly_one_target CHECK (num_nonnulls(turn_id, attempt_id) = 1),
    CONSTRAINT chk_evaluations_scores CHECK (
        relevance_score BETWEEN 1 AND 10
        AND clarity_score BETWEEN 1 AND 10
        AND structure_score BETWEEN 1 AND 10
        AND length_score BETWEEN 1 AND 10
        AND (resume_consistency_score IS NULL OR resume_consistency_score BETWEEN 1 AND 10)
        AND overall_score BETWEEN 1 AND 10
    ),
    CONSTRAINT chk_evaluations_latency CHECK (latency_ms IS NULL OR latency_ms >= 0)
);

CREATE INDEX idx_evaluations_user_created ON answer_evaluations (user_id, created_at DESC);

CREATE TABLE bookmarks (
    id          UUID         NOT NULL,
    user_id     UUID         NOT NULL,
    question_id UUID,
    turn_id     UUID,
    attempt_id  UUID,
    note        VARCHAR(400),
    created_at  TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    CONSTRAINT pk_bookmarks PRIMARY KEY (id),
    CONSTRAINT fk_bookmarks_user FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE CASCADE,
    CONSTRAINT fk_bookmarks_question FOREIGN KEY (question_id) REFERENCES questions (id) ON DELETE CASCADE,
    CONSTRAINT fk_bookmarks_turn FOREIGN KEY (turn_id) REFERENCES interview_turns (id) ON DELETE CASCADE,
    CONSTRAINT fk_bookmarks_attempt FOREIGN KEY (attempt_id) REFERENCES practice_attempts (id) ON DELETE CASCADE,
    CONSTRAINT chk_bookmarks_exactly_one_target CHECK (num_nonnulls(question_id, turn_id, attempt_id) = 1)
);

CREATE UNIQUE INDEX ux_bookmark_user_question ON bookmarks (user_id, question_id) WHERE question_id IS NOT NULL;
CREATE UNIQUE INDEX ux_bookmark_user_turn ON bookmarks (user_id, turn_id) WHERE turn_id IS NOT NULL;
CREATE UNIQUE INDEX ux_bookmark_user_attempt ON bookmarks (user_id, attempt_id) WHERE attempt_id IS NOT NULL;
CREATE INDEX idx_bookmarks_user_created ON bookmarks (user_id, created_at DESC);
