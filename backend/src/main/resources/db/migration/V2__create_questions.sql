CREATE TABLE questions (
    id            BIGINT       NOT NULL AUTO_INCREMENT,
    category      VARCHAR(80)  NOT NULL,
    question_text VARCHAR(500) NOT NULL,
    created_at    DATETIME(6)  NOT NULL,
    PRIMARY KEY (id),
    CONSTRAINT uk_questions_text UNIQUE (question_text)
);

CREATE INDEX idx_questions_category ON questions (category);
