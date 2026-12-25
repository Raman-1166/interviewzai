CREATE TABLE resumes (
    id                UUID         NOT NULL,
    user_id           UUID         NOT NULL,
    original_filename VARCHAR(255) NOT NULL,
    content_type      VARCHAR(100) NOT NULL,
    size_bytes        BIGINT       NOT NULL,
    storage_key       VARCHAR(255) NOT NULL,
    sha256            CHAR(64)     NOT NULL,
    parse_status      VARCHAR(20)  NOT NULL DEFAULT 'PENDING',
    parse_error       VARCHAR(500),
    raw_text          TEXT,
    summary           TEXT,
    experience_years  NUMERIC(4, 1),
    is_active         BOOLEAN      NOT NULL DEFAULT TRUE,
    version           INT          NOT NULL DEFAULT 1,
    parsed_at         TIMESTAMPTZ,
    created_at        TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    updated_at        TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    CONSTRAINT pk_resumes PRIMARY KEY (id),
    CONSTRAINT fk_resumes_user FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE CASCADE,
    CONSTRAINT uk_resumes_storage_key UNIQUE (storage_key),
    CONSTRAINT chk_resumes_size CHECK (size_bytes > 0 AND size_bytes <= 5242880),
    CONSTRAINT chk_resumes_parse_status CHECK (parse_status IN ('PENDING', 'PROCESSING', 'COMPLETED', 'FAILED')),
    CONSTRAINT chk_resumes_exp_years CHECK (experience_years IS NULL OR (experience_years >= 0 AND experience_years <= 60)),
    CONSTRAINT chk_resumes_version CHECK (version >= 1)
);

CREATE UNIQUE INDEX ux_resumes_one_active ON resumes (user_id) WHERE is_active = TRUE;
CREATE INDEX idx_resumes_user_created ON resumes (user_id, created_at DESC);

CREATE TABLE resume_skills (
    id         UUID        NOT NULL,
    resume_id  UUID        NOT NULL,
    user_id    UUID        NOT NULL,
    name       VARCHAR(80) NOT NULL,
    category   VARCHAR(32) NOT NULL DEFAULT 'OTHER',
    source     VARCHAR(16) NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT pk_resume_skills PRIMARY KEY (id),
    CONSTRAINT fk_resume_skills_resume FOREIGN KEY (resume_id) REFERENCES resumes (id) ON DELETE CASCADE,
    CONSTRAINT fk_resume_skills_user FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE CASCADE,
    CONSTRAINT chk_resume_skills_category CHECK (category IN ('LANGUAGE', 'FRAMEWORK', 'CLOUD', 'DATA', 'TOOL', 'SOFT_SKILL', 'OTHER')),
    CONSTRAINT chk_resume_skills_source CHECK (source IN ('EXTRACTED', 'USER_ADDED'))
);

CREATE UNIQUE INDEX ux_resume_skill_name ON resume_skills (resume_id, LOWER(name));
CREATE INDEX idx_resume_skills_user ON resume_skills (user_id, resume_id);

CREATE TABLE resume_projects (
    id           UUID         NOT NULL,
    resume_id    UUID         NOT NULL,
    user_id      UUID         NOT NULL,
    title        VARCHAR(150) NOT NULL,
    role_title   VARCHAR(100),
    description  TEXT         NOT NULL,
    technologies JSONB        NOT NULL DEFAULT '[]'::jsonb,
    highlights   JSONB        NOT NULL DEFAULT '[]'::jsonb,
    source       VARCHAR(16)  NOT NULL,
    sort_order   SMALLINT     NOT NULL DEFAULT 0,
    created_at   TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    updated_at   TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    CONSTRAINT pk_resume_projects PRIMARY KEY (id),
    CONSTRAINT fk_resume_projects_resume FOREIGN KEY (resume_id) REFERENCES resumes (id) ON DELETE CASCADE,
    CONSTRAINT fk_resume_projects_user FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE CASCADE,
    CONSTRAINT chk_resume_projects_source CHECK (source IN ('EXTRACTED', 'USER_ADDED')),
    CONSTRAINT chk_resume_projects_sort CHECK (sort_order >= 0)
);

CREATE INDEX idx_resume_projects_resume ON resume_projects (resume_id, sort_order);
CREATE INDEX idx_resume_projects_user ON resume_projects (user_id);
