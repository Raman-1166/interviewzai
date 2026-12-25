package com.hrroundtrainer.ai;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Rule-based feedback used when AI_PROVIDER=mock. It needs no API key and gives the same
 * result for the same answer. The better answer uses only words from the answer: fillers
 * are removed, sentences are reordered and long answers are cut. Nothing is invented.
 */
public class MockAiFeedbackService implements AiFeedbackService {

    public static final String PROVIDER = "mock";

    private static final int MAX_SUGGESTIONS = 5;
    private static final int MAX_BETTER_ANSWER_WORDS = 160;
    private static final int MAX_SINGLE_SENTENCE_WORDS = 200;

    private static final Pattern WHITESPACE = Pattern.compile("\\s+");
    private static final Pattern SENTENCE_BOUNDARY = Pattern.compile("(?<=[.!?])\\s+");
    private static final Pattern WORDS = Pattern.compile("[\\p{L}\\p{N}']+");
    private static final Pattern FILLER_TOKEN = Pattern.compile(
            "(?i)(?:,\\s*)?\\b(?:um|uh|uhm|basically|actually|literally|honestly)\\b\\s*,?\\s*");
    private static final Pattern FILLER_PHRASE = Pattern.compile("(?i)\\byou\\s+know\\b[,\\s]*");

    private static final List<String> STRUCTURE_MARKERS = List.of(
            "because", "so", "then", "first", "next", "after", "before", "finally",
            "as a result", "led to", "learned", "situation", "task", "action", "decided", "therefore");

    private static final List<String> RESULT_MARKERS = List.of(
            "result", "as a result", "led to", "learned", "achieved", "improved", "reduced",
            "increased", "delivered", "saved", "completed", "launched", "finished");

    @Override
    public FeedbackResult evaluate(String question, String answer) {
        String cleaned = clean(answer);
        int wordCount = countWords(answer);
        int sentenceCount = Math.max(1, splitSentences(answer).size());
        double averageSentenceLength = (double) wordCount / sentenceCount;
        int fillerCount = countFillers(answer);

        int clarity = scoreClarity(wordCount, averageSentenceLength, fillerCount);
        int structure = scoreStructure(answer, wordCount, sentenceCount);
        int length = scoreLength(wordCount);

        List<String> suggestions = buildSuggestions(clarity, structure, length, wordCount,
                averageSentenceLength, fillerCount);
        String betterAnswer = buildBetterAnswer(cleaned);

        return new FeedbackResult(clarity, structure, length, suggestions, betterAnswer);
    }

    @Override
    public String providerName() {
        return PROVIDER;
    }

    private static int scoreClarity(int wordCount, double averageSentenceLength, int fillerCount) {
        int score = 8;
        if (wordCount < 8) {
            score -= 2;
        }
        if (averageSentenceLength > 28) {
            score -= 2;
        } else if (averageSentenceLength > 22) {
            score -= 1;
        }
        if (fillerCount >= 1) {
            score -= 1;
        }
        if (fillerCount >= 3) {
            score -= 1;
        }
        if (fillerCount >= 6) {
            score -= 1;
        }
        return clamp(score);
    }

    private static int scoreStructure(String answer, int wordCount, int sentenceCount) {
        int markers = countDistinctMarkers(answer, STRUCTURE_MARKERS);
        int score = 2 + Math.min(4, markers);
        if (wordCount < 15) {
            score -= 1;
        }
        if (sentenceCount >= 3) {
            score += 1;
        }
        if (sentenceCount >= 5) {
            score += 1;
        }
        if (sentenceCount >= 7) {
            score += 1;
        }
        if (wordCount >= 40) {
            score += 1;
        }
        return clamp(score);
    }

    private static int scoreLength(int wordCount) {
        if (wordCount < 10) {
            return 2;
        }
        if (wordCount < 25) {
            return 4;
        }
        if (wordCount < 45) {
            return 6;
        }
        if (wordCount < 60) {
            return 8;
        }
        if (wordCount <= 180) {
            return 9;
        }
        if (wordCount <= 280) {
            return 7;
        }
        if (wordCount <= 400) {
            return 5;
        }
        return 3;
    }

    private static List<String> buildSuggestions(int clarity, int structure, int length, int wordCount,
                                                 double averageSentenceLength, int fillerCount) {
        List<String> suggestions = new ArrayList<>();

        if (fillerCount > 0) {
            suggestions.add("Remove filler words such as 'um', 'basically' and 'actually'.");
        }
        if (clarity <= 6) {
            if (wordCount < 8) {
                suggestions.add("Give a full answer. One short sentence is not enough to judge your clarity.");
            } else if (averageSentenceLength > 22) {
                suggestions.add("Use shorter sentences. Aim for about 15 to 20 words each.");
            } else {
                suggestions.add("Make each point clearer with simple, direct words.");
            }
        }
        if (structure <= 6) {
            suggestions.add("Answer in a clear order: situation, task, action, result.");
        }
        if (wordCount > 280) {
            suggestions.add("Cut the answer to about 150 words. Keep only the most important facts.");
        } else if (length <= 4) {
            suggestions.add("Add real detail: what was your task, what did you do, and what changed?");
        } else if (length == 6) {
            suggestions.add("Add one more real detail so the answer reaches about 60 words.");
        } else if (length == 7) {
            suggestions.add("Trim a little to bring the answer near 150 words.");
        }

        if (suggestions.isEmpty()) {
            suggestions.add("Strong answer. Keep this structure and practise it aloud.");
        }
        if (suggestions.size() > MAX_SUGGESTIONS) {
            return List.copyOf(suggestions.subList(0, MAX_SUGGESTIONS));
        }
        return List.copyOf(suggestions);
    }

    /**
     * Uses only sentences from the cleaned answer. A sentence with a result marker goes last,
     * long answers are cut to a word budget, and the result is split into 3 short paragraphs.
     */
    private static String buildBetterAnswer(String cleaned) {
        List<String> sentences = splitSentences(cleaned);
        if (sentences.isEmpty()) {
            return cleaned;
        }
        if (sentences.size() == 1) {
            return limitSingleSentence(sentences.get(0));
        }

        List<String> ordered = new ArrayList<>(sentences);
        String resultSentence = null;
        for (int i = ordered.size() - 1; i >= 0; i--) {
            if (containsMarker(ordered.get(i), RESULT_MARKERS)) {
                if (i != ordered.size() - 1) {
                    resultSentence = ordered.remove(i);
                }
                break;
            }
        }

        List<String> chosen = new ArrayList<>();
        int totalWords = ordered.stream().mapToInt(MockAiFeedbackService::countWords).sum();
        if (totalWords <= MAX_BETTER_ANSWER_WORDS) {
            chosen.addAll(ordered);
        } else {
            int used = 0;
            for (String sentence : ordered) {
                int words = countWords(sentence);
                if (chosen.isEmpty() || used + words <= MAX_BETTER_ANSWER_WORDS) {
                    chosen.add(sentence);
                    used += words;
                }
            }
        }
        if (resultSentence != null && !chosen.contains(resultSentence)) {
            chosen.add(resultSentence);
        }

        if (chosen.size() >= 4) {
            return chosen.get(0)
                    + "\n\n" + String.join(" ", chosen.subList(1, chosen.size() - 1))
                    + "\n\n" + chosen.get(chosen.size() - 1);
        }
        return limitSingleSentence(String.join(" ", chosen));
    }

    /**
     * A single very long sentence keeps only its first words, taken from the answer itself.
     */
    private static String limitSingleSentence(String sentence) {
        int wordCount = countWords(sentence);
        if (wordCount <= MAX_SINGLE_SENTENCE_WORDS) {
            return sentence;
        }
        Matcher matcher = WORDS.matcher(sentence);
        int end = 0;
        for (int i = 0; i < MAX_BETTER_ANSWER_WORDS && matcher.find(); i++) {
            end = matcher.end();
        }
        return sentence.substring(0, end) + "\u2026";
    }

    private static String clean(String answer) {
        String original = WHITESPACE.matcher(answer.trim()).replaceAll(" ");
        String text = FILLER_PHRASE.matcher(original).replaceAll("");
        text = FILLER_TOKEN.matcher(text).replaceAll("");
        text = WHITESPACE.matcher(text).replaceAll(" ").trim();
        text = text.replaceAll("\\s+([,.!?;:])", "$1");
        text = text.replaceAll("\\s+,", ",");
        while (text.startsWith(",") || text.startsWith(".")) {
            text = text.substring(1).trim();
        }
        if (text.endsWith(",")) {
            text = text.substring(0, text.length() - 1).trim();
        }
        return text.isEmpty() ? original : text;
    }

    private static List<String> splitSentences(String text) {
        return Arrays.stream(SENTENCE_BOUNDARY.split(text.trim()))
                .map(String::trim)
                .filter(sentence -> !sentence.isEmpty())
                .toList();
    }

    private static int countWords(String text) {
        int count = 0;
        Matcher matcher = WORDS.matcher(text);
        while (matcher.find()) {
            count++;
        }
        return count;
    }

    private static int countFillers(String text) {
        int count = 0;
        Matcher tokens = FILLER_TOKEN.matcher(text);
        while (tokens.find()) {
            count++;
        }
        Matcher phrases = FILLER_PHRASE.matcher(text);
        while (phrases.find()) {
            count++;
        }
        return count;
    }

    private static int countDistinctMarkers(String text, List<String> markers) {
        int found = 0;
        for (String marker : markers) {
            if (containsMarker(text, List.of(marker))) {
                found++;
            }
        }
        return found;
    }

    private static boolean containsMarker(String text, List<String> markers) {
        for (String marker : markers) {
            Pattern pattern = Pattern.compile("(?i)(?<![\\p{L}])" + Pattern.quote(marker) + "(?![\\p{L}])");
            if (pattern.matcher(text).find()) {
                return true;
            }
        }
        return false;
    }

    private static int clamp(int score) {
        return Math.max(1, Math.min(10, score));
    }
}
