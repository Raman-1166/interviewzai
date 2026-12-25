package com.interviewcoach.ai;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Deterministic, key-free mock AI provider. All scores and reports are explicitly flagged
 * with isDemoScore/isDemoReport = true so the UI labels them as Demo Scores.
 * Never invents facts or experience not present in the user's own text.
 */
public class MockAiProvider implements AiProvider {

    private static final List<String> FILLER_WORDS = List.of(
            "um", "uh", "like", "basically", "actually", "literally", "kind of", "sort of", "you know");

    private static final List<String> SITUATION_MARKERS = List.of("when", "while", "during", "situation", "at my");
    private static final List<String> TASK_MARKERS = List.of("needed to", "goal", "task", "responsible", "objective", "had to");
    private static final List<String> ACTION_MARKERS = List.of("i built", "i led", "i designed", "first", "then", "implemented", "decided", "coordinated", "fixed");
    private static final List<String> RESULT_MARKERS = List.of("result", "as a result", "improved", "reduced", "increased", "saved", "delivered", "learned", "outcome", "%");

    private static final Map<String, String> SKILL_CATALOG = new LinkedHashMap<>();

    static {
        SKILL_CATALOG.put("java", "LANGUAGE");
        SKILL_CATALOG.put("python", "LANGUAGE");
        SKILL_CATALOG.put("typescript", "LANGUAGE");
        SKILL_CATALOG.put("javascript", "LANGUAGE");
        SKILL_CATALOG.put("sql", "DATA");
        SKILL_CATALOG.put("go", "LANGUAGE");
        SKILL_CATALOG.put("spring boot", "FRAMEWORK");
        SKILL_CATALOG.put("react", "FRAMEWORK");
        SKILL_CATALOG.put("node.js", "FRAMEWORK");
        SKILL_CATALOG.put("angular", "FRAMEWORK");
        SKILL_CATALOG.put("postgresql", "DATA");
        SKILL_CATALOG.put("postgres", "DATA");
        SKILL_CATALOG.put("mysql", "DATA");
        SKILL_CATALOG.put("mongodb", "DATA");
        SKILL_CATALOG.put("redis", "DATA");
        SKILL_CATALOG.put("docker", "CLOUD");
        SKILL_CATALOG.put("kubernetes", "CLOUD");
        SKILL_CATALOG.put("aws", "CLOUD");
        SKILL_CATALOG.put("gcp", "CLOUD");
        SKILL_CATALOG.put("azure", "CLOUD");
        SKILL_CATALOG.put("git", "TOOL");
        SKILL_CATALOG.put("kafka", "DATA");
        SKILL_CATALOG.put("rest", "FRAMEWORK");
        SKILL_CATALOG.put("graphql", "FRAMEWORK");
        SKILL_CATALOG.put("ci/cd", "CLOUD");
        SKILL_CATALOG.put("communication", "SOFT_SKILL");
        SKILL_CATALOG.put("leadership", "SOFT_SKILL");
    }

    private static final Pattern YEARS_PATTERN = Pattern.compile("(?i)\\b(\\d{1,2})\\+?\\s*(?:years?|yrs?)\\b");
    private static final Pattern WORD_PATTERN = Pattern.compile("[A-Za-z0-9']+");
    private static final Pattern STOPWORDS = Pattern.compile(
            "^(tell|about|time|your|with|that|this|have|from|what|when|would|could|should|into|they|them|their|were|been|does|make|most|more|some|very)$");

    @Override
    public AiModels.ResumeProfileDraft extractResumeProfile(String rawText) {
        String safe = rawText == null ? "" : rawText;
        String lower = safe.toLowerCase(Locale.ROOT);

        List<AiModels.ExtractedSkill> skills = new ArrayList<>();
        for (Map.Entry<String, String> entry : SKILL_CATALOG.entrySet()) {
            String skill = entry.getKey();
            Pattern p = Pattern.compile("(?i)(?<![a-z0-9])" + Pattern.quote(skill) + "(?![a-z0-9])");
            if (p.matcher(lower).find()) {
                skills.add(new AiModels.ExtractedSkill(capitalizeSkill(skill), entry.getValue()));
            }
        }

        Double years = null;
        Matcher ym = YEARS_PATTERN.matcher(safe);
        while (ym.find()) {
            double candidate = Double.parseDouble(ym.group(1));
            if (candidate >= 0 && candidate <= 45 && (years == null || candidate > years)) {
                years = candidate;
            }
        }

        List<AiModels.ExtractedProject> projects = extractProjects(safe, skills);
        String summary = skills.isEmpty()
                ? "Resume text extracted. Review and add your key skills and projects."
                : "Detected " + skills.size() + " skill(s) and " + projects.size()
                  + " project section(s) using demo keyword extraction. Please review and edit before interviewing.";

        return new AiModels.ResumeProfileDraft(summary, years, skills, projects);
    }

    @Override
    public List<AiModels.GeneratedQuestion> generateInterviewQuestions(
            AiModels.ResumeContext resume,
            List<AiModels.BankQuestionPrompt> bank,
            String targetRole,
            int count
    ) {
        int safeCount = Math.clamp(count, 10, 12);
        List<AiModels.GeneratedQuestion> out = new ArrayList<>();
        Set<String> seen = new LinkedHashSet<>();

        // Always start with an introduction question from the bank if present.
        bank.stream()
                .filter(q -> q.questionText().toLowerCase(Locale.ROOT).contains("tell me about yourself"))
                .findFirst()
                .ifPresent(q -> addUnique(out, seen, new AiModels.GeneratedQuestion(
                        q.id(), false, null, null, q.questionText())));

        // Add resume-grounded questions (up to 4) referencing actual extracted/edited projects and skills.
        if (resume != null) {
            for (AiModels.ResumeContext.ProjectSnippet project : resume.projects()) {
                if (out.size() >= safeCount || out.size() >= 4) {
                    break;
                }
                String qText = "Walk me through your role and the hardest trade-off you faced in \""
                        + project.title() + "\". What was the outcome?";
                addUnique(out, seen, new AiModels.GeneratedQuestion(
                        null, true, "PROJECT", truncate(project.title(), 140), qText));
            }
            for (String skill : resume.skills()) {
                if (out.size() >= safeCount || out.size() >= 5) {
                    break;
                }
                String qText = "Tell me about a situation where your experience with "
                        + skill + " helped solve a team or delivery challenge.";
                addUnique(out, seen, new AiModels.GeneratedQuestion(
                        null, true, "SKILL", truncate(skill, 140), qText));
            }
        }

        // Fill remaining slots with diverse HR bank questions.
        for (AiModels.BankQuestionPrompt q : bank) {
            if (out.size() >= safeCount) {
                break;
            }
            addUnique(out, seen, new AiModels.GeneratedQuestion(
                    q.id(), false, null, null, q.questionText()));
        }

        // Fallback padding only if bank was smaller than requested count (rare unit-test edge case).
        int idx = 1;
        while (out.size() < safeCount) {
            String roleSuffix = (targetRole != null && !targetRole.isBlank()) ? " as a " + targetRole : "";
            addUnique(out, seen, new AiModels.GeneratedQuestion(
                    null, false, null, null,
                    "Share example #" + idx++ + " of how you measured success in a past task" + roleSuffix + "."));
        }
        return out.subList(0, safeCount);
    }

    @Override
    public AiModels.FollowUpDecision generateFollowUp(AiModels.FollowUpRequest request) {
        if (request.remainingBudget() <= 0) {
            return new AiModels.FollowUpDecision(false, null, null);
        }
        String answer = request.candidateAnswer() == null ? "" : request.candidateAnswer().trim();
        String lower = answer.toLowerCase(Locale.ROOT);
        int words = countWords(answer);
        boolean hasResult = containsAny(lower, RESULT_MARKERS);

        if (!hasResult) {
            return new AiModels.FollowUpDecision(
                    true,
                    "What was the concrete outcome or what would you do differently next time?",
                    "RESULT"
            );
        }
        if (words < 55) {
            return new AiModels.FollowUpDecision(
                    true,
                    "Can you walk me through the specific actions you personally took in that example?",
                    "ACTION"
            );
        }
        return new AiModels.FollowUpDecision(false, null, null);
    }

    @Override
    public AiModels.EvaluationResult evaluateAnswer(AiModels.EvaluationRequest request) {
        long start = System.nanoTime();
        String answer = request.answerText() == null ? "" : request.answerText().trim();
        String lower = answer.toLowerCase(Locale.ROOT);
        int words = countWords(answer);

        // 1. Relevance: keyword overlap with question + substantive response check.
        int relevance = scoreRelevance(request.questionText(), lower, words);

        // 2. Clarity: penalize filler words and overly long run-on sentences.
        int fillerCount = countFillers(lower);
        double avgSentenceLen = averageSentenceLength(answer);
        int clarity = 9 - Math.min(4, fillerCount) - (avgSentenceLen > 32 ? 2 : avgSentenceLen > 24 ? 1 : 0);
        if (words < 15) {
            clarity -= 2;
        }
        clarity = ScoreCalculator.clampScore(clarity);

        // 3. Structure (STAR)
        List<String> missingStar = new ArrayList<>();
        int starHits = 0;
        if (containsAny(lower, SITUATION_MARKERS)) {
            starHits++;
        } else {
            missingStar.add("SITUATION");
        }
        if (containsAny(lower, TASK_MARKERS)) {
            starHits++;
        } else {
            missingStar.add("TASK");
        }
        if (containsAny(lower, ACTION_MARKERS)) {
            starHits++;
        } else {
            missingStar.add("ACTION");
        }
        if (containsAny(lower, RESULT_MARKERS)) {
            starHits++;
        } else {
            missingStar.add("RESULT");
        }
        int structure = ScoreCalculator.clampScore(3 + starHits * 2 - (starHits == 4 ? 1 : 0));

        // 4. Length (target 90-220 words for focused 1-2 minute spoken HR answer)
        int length;
        if (words >= 90 && words <= 220) {
            length = 9;
        } else if (words >= 60 && words <= 280) {
            length = 7;
        } else if (words >= 35 && words <= 350) {
            length = 5;
        } else if (words >= 15) {
            length = 3;
        } else {
            length = 2;
        }

        // 5. Resume Consistency (NULL when no resume attached — never fabricated)
        Integer consistency = null;
        String consistencyNotes = "No resume attached (training mode).";
        if (request.hasResume() && request.resumeContext() != null) {
            List<String> refs = new ArrayList<>(request.resumeContext().skills());
            request.resumeContext().projects().forEach(p -> refs.add(p.title()));
            long matched = refs.stream()
                    .filter(r -> r != null && !r.isBlank() && lower.contains(r.toLowerCase(Locale.ROOT)))
                    .count();
            if (refs.isEmpty()) {
                consistency = 6;
                consistencyNotes = "Demo check: resume has no skills or projects listed yet.";
            } else if (matched >= 2) {
                consistency = 9;
                consistencyNotes = "Demo check: answer references " + matched + " skills/projects from your resume.";
            } else if (matched == 1) {
                consistency = 7;
                consistencyNotes = "Demo check: answer references 1 skill/project from your resume.";
            } else {
                consistency = 5;
                consistencyNotes = "Demo check: consider connecting your answer to a specific skill or project on your resume.";
            }
        }

        double overall = ScoreCalculator.computeOverall(relevance, clarity, structure, length, consistency);

        List<String> strengths = new ArrayList<>();
        if (clarity >= 8) {
            strengths.add("Clear, concise phrasing with minimal filler words.");
        }
        if (structure >= 7) {
            strengths.add("Good progression through context, actions, and outcome.");
        }
        if (length >= 8) {
            strengths.add("Well-paced answer length for a live HR round.");
        }
        if (strengths.isEmpty()) {
            strengths.add("Direct attempt recorded — tighten structure and outcome to raise your score.");
        }

        List<String> tips = new ArrayList<>();
        if (fillerCount > 0) {
            tips.add("Remove filler words (" + fillerCount + " detected, e.g. 'um', 'basically', 'actually').");
        }
        if (!missingStar.isEmpty()) {
            tips.add("Add the missing STAR elements: " + String.join(", ", missingStar) + ".");
        }
        if (words < 90) {
            tips.add("Expand with concrete detail and impact (aim for 90-220 words).");
        } else if (words > 220) {
            tips.add("Trim repetition to stay focused (aim for 90-220 words).");
        }
        if (avgSentenceLen > 24) {
            tips.add("Split long sentences so the interviewer can follow easily.");
        }
        if (tips.isEmpty()) {
            tips.add("Add one verifiable metric from your own work to make the result more memorable.");
        }

        String betterAnswer = rewriteUsingOnlyUserWords(answer);
        int latencyMs = (int) Math.max(0L, (System.nanoTime() - start) / 1_000_000L);

        return new AiModels.EvaluationResult(
                relevance,
                clarity,
                structure,
                length,
                consistency,
                overall,
                true,
                strengths,
                tips.subList(0, Math.min(5, tips.size())),
                missingStar,
                consistencyNotes,
                betterAnswer,
                providerName(),
                "deterministic-mock-v1",
                latencyMs
        );
    }

    @Override
    public AiModels.SessionReport generateSessionReport(
            String targetRole,
            List<AiModels.ReportTurnSummary> turns,
            AiModels.ResumeContext resume
    ) {
        if (turns == null || turns.isEmpty()) {
            return new AiModels.SessionReport(
                    "Demo report: no evaluated answers were recorded for this session.",
                    List.of(),
                    List.of("Complete at least one question to generate strengths and drills."),
                    "No turns evaluated.",
                    List.of("Practice 'Tell me about yourself.' using present-past-future structure."),
                    true,
                    providerName(),
                    "deterministic-mock-v1"
            );
        }

        double avgRel = turns.stream().mapToInt(AiModels.ReportTurnSummary::relevanceScore).average().orElse(0);
        double avgCla = turns.stream().mapToInt(AiModels.ReportTurnSummary::clarityScore).average().orElse(0);
        double avgStr = turns.stream().mapToInt(AiModels.ReportTurnSummary::structureScore).average().orElse(0);
        double avgLen = turns.stream().mapToInt(AiModels.ReportTurnSummary::lengthScore).average().orElse(0);
        double avgOverall = turns.stream().mapToDouble(AiModels.ReportTurnSummary::overallScore).average().orElse(0);

        Map<String, Double> dims = new LinkedHashMap<>();
        dims.put("Relevance", avgRel);
        dims.put("Clarity", avgCla);
        dims.put("Structure", avgStr);
        dims.put("Length", avgLen);

        List<Map.Entry<String, Double>> sorted = dims.entrySet().stream()
                .sorted(Map.Entry.comparingByValue())
                .toList();

        String weakest = sorted.getFirst().getKey();
        String strongest = sorted.getLast().getKey();

        List<String> drills = List.of(
                "Drill your lowest dimension (" + weakest + "): rewrite 2 past answers focusing specifically on it.",
                "Practice ending every story with a single clear result sentence (what changed and what you learned).",
                "Retry the lowest-scoring question in Training Mode and compare score deltas."
        );

        String summary = String.format(Locale.ROOT,
                "Demo report across %d evaluated answer(s)%s: average Demo Score is %.2f/10. Strongest area: %s (%.1f/10). Biggest opportunity: %s (%.1f/10).",
                turns.size(),
                targetRole != null && !targetRole.isBlank() ? " for " + targetRole : "",
                avgOverall,
                strongest, sorted.getLast().getValue(),
                weakest, sorted.getFirst().getValue());

        return new AiModels.SessionReport(
                summary,
                List.of("Strongest consistent area: " + strongest + "."),
                List.of("Primary growth area: " + weakest + "."),
                "Demo check: real semantic resume consistency verification activates when an AI API key is configured.",
                drills,
                true,
                providerName(),
                "deterministic-mock-v1"
        );
    }

    @Override
    public String providerName() {
        return "mock";
    }

    @Override
    public boolean isDemoProvider() {
        return true;
    }

    private static List<AiModels.ExtractedProject> extractProjects(String rawText, List<AiModels.ExtractedSkill> skills) {
        List<AiModels.ExtractedProject> projects = new ArrayList<>();
        String[] lines = rawText.split("\\r?\\n");
        boolean inProjectsSection = false;
        for (String line : lines) {
            String trimmed = line.trim();
            if (trimmed.isEmpty()) {
                continue;
            }
            String lower = trimmed.toLowerCase(Locale.ROOT);
            if (lower.matches("^(projects?|key projects?|selected projects?)\\s*:?$")) {
                inProjectsSection = true;
                continue;
            }
            if (inProjectsSection && lower.matches("^(education|skills?|experience|certifications?|summary)\\s*:?$")) {
                inProjectsSection = false;
                continue;
            }
            if (inProjectsSection && projects.size() < 6) {
                String clean = trimmed.replaceFirst("^[-*•]+\\s*", "");
                if (clean.length() >= 8) {
                    String[] parts = clean.split("[:\\-–—]", 2);
                    String title = truncate(parts[0].trim(), 120);
                    String desc = parts.length > 1 ? parts[1].trim() : clean;
                    List<String> tech = skills.stream()
                            .map(AiModels.ExtractedSkill::name)
                            .filter(s -> clean.toLowerCase(Locale.ROOT).contains(s.toLowerCase(Locale.ROOT)))
                            .limit(6)
                            .toList();
                    projects.add(new AiModels.ExtractedProject(title, null, desc, tech, List.of()));
                }
            }
        }
        return projects;
    }

    private static String rewriteUsingOnlyUserWords(String rawAnswer) {
        if (rawAnswer == null || rawAnswer.isBlank()) {
            return "";
        }
        String cleaned = rawAnswer;
        for (String filler : FILLER_WORDS) {
            cleaned = cleaned.replaceAll("(?i)\\b" + Pattern.quote(filler) + "\\b,?\\s*", "");
        }
        cleaned = cleaned.replaceAll("\\s{2,}", " ").trim();
        String[] sentences = cleaned.split("(?<=[.!?])\\s+");
        if (sentences.length <= 2) {
            return cleaned;
        }
        List<String> contextAndAction = new ArrayList<>();
        List<String> resultSentences = new ArrayList<>();
        for (String sentence : sentences) {
            String trimmed = sentence.trim();
            if (trimmed.isEmpty()) {
                continue;
            }
            if (containsAny(trimmed.toLowerCase(Locale.ROOT), RESULT_MARKERS)) {
                resultSentences.add(trimmed);
            } else {
                contextAndAction.add(trimmed);
            }
        }
        List<String> ordered = new ArrayList<>(contextAndAction);
        ordered.addAll(resultSentences);
        if (ordered.size() >= 3) {
            int mid = ordered.size() - 1;
            return ordered.getFirst() + "\n\n"
                    + String.join(" ", ordered.subList(1, mid)) + "\n\n"
                    + ordered.get(mid);
        }
        return String.join("\n\n", ordered);
    }

    private static int scoreRelevance(String question, String answerLower, int wordCount) {
        if (wordCount < 10) {
            return 3;
        }
        Set<String> qTokens = extractMeaningfulTokens(question);
        Set<String> aTokens = extractMeaningfulTokens(answerLower);
        if (qTokens.isEmpty()) {
            return wordCount >= 40 ? 7 : 5;
        }
        long overlap = qTokens.stream().filter(aTokens::contains).count();
        double ratio = (double) overlap / qTokens.size();
        int base = 5 + (int) Math.round(ratio * 4.0) + (wordCount >= 60 ? 1 : 0);
        return ScoreCalculator.clampScore(base);
    }

    private static Set<String> extractMeaningfulTokens(String text) {
        if (text == null) {
            return Set.of();
        }
        Set<String> tokens = new LinkedHashSet<>();
        Matcher m = WORD_PATTERN.matcher(text.toLowerCase(Locale.ROOT));
        while (m.find()) {
            String tok = m.group();
            if (tok.length() >= 4 && !STOPWORDS.matcher(tok).matches()) {
                tokens.add(tok);
            }
        }
        return tokens;
    }

    private static int countFillers(String lower) {
        int count = 0;
        for (String filler : FILLER_WORDS) {
            Matcher m = Pattern.compile("\\b" + Pattern.quote(filler) + "\\b").matcher(lower);
            while (m.find()) {
                count++;
            }
        }
        return count;
    }

    private static double averageSentenceLength(String text) {
        String[] sentences = text.split("[.!?]+");
        long valid = Arrays.stream(sentences).filter(s -> !s.trim().isEmpty()).count();
        return valid == 0 ? 0 : (double) countWords(text) / valid;
    }

    private static int countWords(String text) {
        if (text == null || text.isBlank()) {
            return 0;
        }
        return text.trim().split("\\s+").length;
    }

    private static boolean containsAny(String lower, List<String> markers) {
        return markers.stream().anyMatch(lower::contains);
    }

    private static void addUnique(List<AiModels.GeneratedQuestion> list, Set<String> seen, AiModels.GeneratedQuestion q) {
        if (seen.add(q.questionText().toLowerCase(Locale.ROOT))) {
            list.add(q);
        }
    }

    private static String truncate(String s, int max) {
        return s.length() <= max ? s : s.substring(0, max);
    }

    private static String capitalizeSkill(String skill) {
        return switch (skill) {
            case "aws" -> "AWS";
            case "gcp" -> "GCP";
            case "sql" -> "SQL";
            case "rest" -> "REST";
            case "ci/cd" -> "CI/CD";
            case "graphql" -> "GraphQL";
            case "node.js" -> "Node.js";
            case "spring boot" -> "Spring Boot";
            case "postgresql" -> "PostgreSQL";
            case "mongodb" -> "MongoDB";
            case "mysql" -> "MySQL";
            case "typescript" -> "TypeScript";
            case "javascript" -> "JavaScript";
            default -> Character.toUpperCase(skill.charAt(0)) + skill.substring(1);
        };
    }
}
