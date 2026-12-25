CREATE TABLE attempts (
    id              BIGINT        NOT NULL AUTO_INCREMENT,
    user_id         BIGINT        NOT NULL,
    question_id     BIGINT        NOT NULL,
    answer_text     VARCHAR(5000) NOT NULL,
    clarity_score   TINYINT       NOT NULL,
    structure_score TINYINT       NOT NULL,
    length_score    TINYINT       NOT NULL,
    suggestions     VARCHAR(2000) NOT NULL,
    better_answer   VARCHAR(5000) NOT NULL,
    provider        VARCHAR(40)   NOT NULL,
    created_at      DATETIME(6)   NOT NULL,
    PRIMARY KEY (id),
    CONSTRAINT fk_attempts_user FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE CASCADE,
    CONSTRAINT fk_attempts_question FOREIGN KEY (question_id) REFERENCES questions (id) ON DELETE RESTRICT,
    CONSTRAINT chk_attempts_scores CHECK (
        clarity_score BETWEEN 1 AND 10
        AND structure_score BETWEEN 1 AND 10
        AND length_score BETWEEN 1 AND 10
    )
);

CREATE INDEX idx_attempts_user_created ON attempts (user_id, created_at);
CREATE INDEX idx_attempts_question ON attempts (question_id);
