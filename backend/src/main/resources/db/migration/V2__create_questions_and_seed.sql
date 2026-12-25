CREATE TABLE questions (
    id              UUID         NOT NULL,
    category        VARCHAR(80)  NOT NULL,
    difficulty      VARCHAR(20)  NOT NULL DEFAULT 'MEDIUM',
    question_text   VARCHAR(600) NOT NULL,
    evaluation_hint VARCHAR(500),
    tags            JSONB        NOT NULL DEFAULT '[]'::jsonb,
    is_active       BOOLEAN      NOT NULL DEFAULT TRUE,
    created_by      UUID,
    created_at      TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    updated_at      TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    CONSTRAINT pk_questions PRIMARY KEY (id),
    CONSTRAINT fk_questions_created_by FOREIGN KEY (created_by) REFERENCES users (id) ON DELETE SET NULL,
    CONSTRAINT chk_questions_difficulty CHECK (difficulty IN ('EASY', 'MEDIUM', 'HARD'))
);

CREATE UNIQUE INDEX ux_questions_text_lower ON questions (LOWER(question_text));
CREATE INDEX idx_questions_active_cat ON questions (is_active, category);
CREATE INDEX idx_questions_text_trgm ON questions USING GIN (question_text gin_trgm_ops);
CREATE INDEX idx_questions_tags_gin ON questions USING GIN (tags);

INSERT INTO questions (id, category, difficulty, question_text, evaluation_hint, tags) VALUES
    -- Preserved 24 original HR questions
    ('01900000-0000-7000-8000-000000000001', 'Introduction', 'EASY', 'Tell me about yourself.', 'Concise present-past-future summary tied to the role.', '["intro","overview"]'::jsonb),
    ('01900000-0000-7000-8000-000000000002', 'Introduction', 'EASY', 'Walk me through your resume.', 'Highlight progression, impact, and key transitions without reciting every bullet.', '["intro","resume"]'::jsonb),
    ('01900000-0000-7000-8000-000000000003', 'Introduction', 'EASY', 'What are your greatest strengths?', 'Back 1-2 strengths with concrete examples and measurable impact.', '["intro","strengths"]'::jsonb),
    ('01900000-0000-7000-8000-000000000004', 'Introduction', 'MEDIUM', 'What is your biggest weakness?', 'Name a real, non-critical weakness and active steps taken to improve it.', '["intro","self-awareness"]'::jsonb),
    ('01900000-0000-7000-8000-000000000005', 'Introduction', 'EASY', 'How would a close friend describe you?', 'Keep traits authentic, balanced, and supported by a short story.', '["intro","culture"]'::jsonb),

    ('01900000-0000-7000-8000-000000000006', 'Behavioural (STAR)', 'MEDIUM', 'Tell me about a time you solved a difficult problem.', 'Use STAR with clear problem constraints, options weighed, and result.', '["star","problem-solving"]'::jsonb),
    ('01900000-0000-7000-8000-000000000007', 'Behavioural (STAR)', 'MEDIUM', 'Describe a time you failed. What did you learn?', 'Own the mistake without blaming others and show how behavior changed.', '["star","failure","growth"]'::jsonb),
    ('01900000-0000-7000-8000-000000000008', 'Behavioural (STAR)', 'MEDIUM', 'Tell me about a time you had to meet a tight deadline.', 'Explain prioritization, trade-offs, communication, and final outcome.', '["star","deadlines","prioritization"]'::jsonb),
    ('01900000-0000-7000-8000-000000000009', 'Behavioural (STAR)', 'MEDIUM', 'Give an example of a time you took initiative.', 'Show action taken beyond expectations and measurable benefit.', '["star","initiative","ownership"]'::jsonb),
    ('01900000-0000-7000-8000-000000000010', 'Behavioural (STAR)', 'MEDIUM', 'Describe a time you had to learn a new skill quickly.', 'Detail the learning plan, how you applied it, and what you delivered.', '["star","adaptability","learning"]'::jsonb),

    ('01900000-0000-7000-8000-000000000011', 'Teamwork & Conflict', 'MEDIUM', 'Tell me about a time you disagreed with a teammate. How did you handle it?', 'Show empathy, data-driven discussion, and constructive resolution.', '["teamwork","conflict"]'::jsonb),
    ('01900000-0000-7000-8000-000000000012', 'Teamwork & Conflict', 'EASY', 'Describe a time you helped a colleague who was struggling.', 'Focus on supportive action without taking over or sounding boastful.', '["teamwork","mentorship"]'::jsonb),
    ('01900000-0000-7000-8000-000000000013', 'Teamwork & Conflict', 'MEDIUM', 'Tell me about a time you received difficult feedback.', 'Show openness, concrete follow-through, and improved results.', '["teamwork","feedback"]'::jsonb),
    ('01900000-0000-7000-8000-000000000014', 'Teamwork & Conflict', 'HARD', 'How do you handle a teammate who is not doing their share?', 'Address privately first, clarify expectations, escalate constructively if needed.', '["teamwork","conflict","accountability"]'::jsonb),
    ('01900000-0000-7000-8000-000000000015', 'Teamwork & Conflict', 'MEDIUM', 'Describe a time you worked with someone from a different background or team.', 'Highlight communication adjustments, respect, and shared outcomes.', '["teamwork","collaboration"]'::jsonb),

    ('01900000-0000-7000-8000-000000000016', 'Motivation & Fit', 'EASY', 'Why do you want to work for our company?', 'Connect specific company mission/product traits to your own goals.', '["motivation","company-fit"]'::jsonb),
    ('01900000-0000-7000-8000-000000000017', 'Motivation & Fit', 'EASY', 'Why do you want this role?', 'Align core responsibilities with proven experience and growth interests.', '["motivation","role-fit"]'::jsonb),
    ('01900000-0000-7000-8000-000000000018', 'Motivation & Fit', 'EASY', 'What kind of work environment helps you do your best work?', 'Describe realistic collaboration norms while staying adaptable.', '["motivation","culture"]'::jsonb),
    ('01900000-0000-7000-8000-000000000019', 'Motivation & Fit', 'EASY', 'What motivates you at work?', 'Connect intrinsic motivators to a real example of peak performance.', '["motivation","values"]'::jsonb),

    ('01900000-0000-7000-8000-000000000020', 'Career & Goals', 'EASY', 'Where do you see yourself in five years?', 'Show realistic growth aligned with what this role and company offer.', '["career","goals"]'::jsonb),
    ('01900000-0000-7000-8000-000000000021', 'Career & Goals', 'EASY', 'What are you looking for in your next role?', 'Focus on scope, impact, learning, and team dynamics.', '["career","expectations"]'::jsonb),
    ('01900000-0000-7000-8000-000000000022', 'Career & Goals', 'MEDIUM', 'How do you plan to grow in this role?', 'Identify skills to deepen and concrete learning habits.', '["career","growth"]'::jsonb),
    ('01900000-0000-7000-8000-000000000023', 'Career & Goals', 'MEDIUM', 'Tell me about a goal you set and achieved.', 'Include milestones, obstacles handled, and measurable result.', '["career","achievement","star"]'::jsonb),
    ('01900000-0000-7000-8000-000000000024', 'Career & Goals', 'MEDIUM', 'What would make you leave a job?', 'Stay constructive and professional, focusing on growth, ethics, or alignment.', '["career","retention"]'::jsonb),

    -- Additional 11 questions for deeper HR coverage
    ('01900000-0000-7000-8000-000000000025', 'Leadership & Ownership', 'HARD', 'Tell me about a time you influenced a decision without formal authority.', 'Show persuasion via evidence, stakeholder alignment, and outcome.', '["leadership","influence","star"]'::jsonb),
    ('01900000-0000-7000-8000-000000000026', 'Leadership & Ownership', 'HARD', 'Describe a project where requirements were ambiguous. How did you proceed?', 'Explain how you clarified goals, reduced risk, and iterated with stakeholders.', '["leadership","ambiguity","star"]'::jsonb),
    ('01900000-0000-7000-8000-000000000027', 'Leadership & Ownership', 'MEDIUM', 'Tell me about a time you had to push back on a stakeholder request.', 'Balance respect with clear trade-offs and propose workable alternatives.', '["leadership","communication","star"]'::jsonb),
    ('01900000-0000-7000-8000-000000000028', 'Leadership & Ownership', 'HARD', 'Describe a time you took ownership of a mistake made by your team.', 'Emphasize accountability, mitigation speed, and systemic prevention.', '["leadership","ownership","accountability"]'::jsonb),
    ('01900000-0000-7000-8000-000000000029', 'Prioritization & Pressure', 'MEDIUM', 'How do you handle competing priorities when everything feels urgent?', 'Explain your framework (impact, urgency, dependencies) and an example.', '["prioritization","time-management"]'::jsonb),
    ('01900000-0000-7000-8000-000000000030', 'Prioritization & Pressure', 'MEDIUM', 'Tell me about a time a project scope changed unexpectedly.', 'Describe impact assessment, communication, and smooth adaptation.', '["adaptability","change","star"]'::jsonb),
    ('01900000-0000-7000-8000-000000000031', 'Prioritization & Pressure', 'HARD', 'Describe a high-pressure situation where you had to stay calm and make a call.', 'Show structured decision-making under uncertainty and post-mortem learning.', '["pressure","decision-making","star"]'::jsonb),
    ('01900000-0000-7000-8000-000000000032', 'Communication & Stakeholders', 'MEDIUM', 'Tell me about a time you explained a complex concept to a non-technical audience.', 'Show audience tailoring, analogy/visuals, and verification of understanding.', '["communication","clarity","star"]'::jsonb),
    ('01900000-0000-7000-8000-000000000033', 'Communication & Stakeholders', 'MEDIUM', 'Describe a time you delivered bad news to a customer or manager.', 'Lead clearly with facts, impact, mitigation plan, and follow-up.', '["communication","trust","star"]'::jsonb),
    ('01900000-0000-7000-8000-000000000034', 'Ethics & Integrity', 'HARD', 'Tell me about a time you saw a shortcut that compromised quality or ethics. What did you do?', 'Highlight principles, risk framing, and standing by quality standards.', '["ethics","integrity","star"]'::jsonb),
    ('01900000-0000-7000-8000-000000000035', 'Project Deep Dive', 'MEDIUM', 'Which project on your resume are you most proud of, and why?', 'Tie personal contribution, hard trade-offs, and outcome directly to your resume.', '["resume","project","impact"]'::jsonb)
ON CONFLICT (id) DO NOTHING;
