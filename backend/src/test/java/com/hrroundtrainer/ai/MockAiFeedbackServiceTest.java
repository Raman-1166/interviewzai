package com.hrroundtrainer.ai;

import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.stream.Collectors;

import static org.assertj.core.api.Assertions.assertThat;

class MockAiFeedbackServiceTest {

    private static final String QUESTION = "Tell me about yourself.";

    private final MockAiFeedbackService service = new MockAiFeedbackService();

    private static Set<String> wordsOf(String text) {
        return Arrays.stream(text.toLowerCase(Locale.ROOT).split("[^\\p{L}\\p{N}']+"))
                .filter(word -> !word.isBlank())
                .collect(Collectors.toSet());
    }

    @Test
    void providerNameIsMock() {
        assertThat(service.providerName()).isEqualTo("mock");
    }

    @Test
    void tinyAnswerGetsLowLengthAndStructureScoresWithTips() {
        FeedbackResult result = service.evaluate(QUESTION, "I am good.");

        assertThat(result.clarityScore()).isBetween(1, 10);
        assertThat(result.lengthScore()).isEqualTo(2);
        assertThat(result.structureScore()).isBetween(1, 3);
        assertThat(result.suggestions()).isNotEmpty().hasSizeLessThanOrEqualTo(5);
        assertThat(result.suggestions()).anyMatch(tip -> tip.toLowerCase(Locale.ROOT).contains("add real detail"));
        assertThat(result.betterAnswer()).isEqualTo("I am good.");
    }

    @Test
    void strongStarAnswerScoresWellAndKeepsAllSentences() {
        String answer = "In my last project our team had to move an old service to a new platform. "
                + "My task was to plan the work and keep the team on schedule. "
                + "First I listed every dependency, then I split the work into small steps because we had only six weeks. "
                + "After that I ran a short review every morning so that problems came up early. "
                + "As a result we delivered the service two days early and the number of errors fell by half.";

        FeedbackResult result = service.evaluate(QUESTION, answer);

        assertThat(result.clarityScore()).isGreaterThanOrEqualTo(8);
        assertThat(result.structureScore()).isGreaterThanOrEqualTo(8);
        assertThat(result.lengthScore()).isEqualTo(9);
        assertThat(result.suggestions()).containsExactly("Strong answer. Keep this structure and practise it aloud.");
        String[] paragraphs = result.betterAnswer().split("\n\n");
        assertThat(paragraphs.length).isEqualTo(3);
        assertThat(paragraphs[0]).startsWith("In my last project");
        assertThat(paragraphs[2]).startsWith("As a result we delivered");
    }

    @Test
    void betterAnswerUsesOnlyWordsFromTheAnswer() {
        String answer = "Um, basically I studied accounting and I worked in a bank for two years. "
                + "Actually I liked to explain numbers to people, you know, so I started to teach evening classes. "
                + "Then I learned that clear examples help people more than long reports. "
                + "As a result the class size grew from ten to twenty students.";

        FeedbackResult result = service.evaluate(QUESTION, answer);

        Set<String> answerWords = wordsOf(answer);
        Set<String> betterWords = wordsOf(result.betterAnswer());
        assertThat(answerWords).containsAll(betterWords);
        assertThat(betterWords).doesNotContain("um", "basically", "actually");
        assertThat(result.betterAnswer().toLowerCase(Locale.ROOT)).doesNotContain("you know");
        assertThat(result.betterAnswer()).endsWith("As a result the class size grew from ten to twenty students.");
    }

    @Test
    void betterAnswerMovesResultSentenceToTheEnd() {
        String answer = "I learned to test my code early. "
                + "I joined a small team and we wrote a web shop in three months. "
                + "We added unit tests for the most important parts. "
                + "I also wrote a short guide for new testers.";

        FeedbackResult result = service.evaluate(QUESTION, answer);

        String[] paragraphs = result.betterAnswer().split("\n\n");
        assertThat(paragraphs.length).isEqualTo(3);
        assertThat(paragraphs[0]).isEqualTo("I joined a small team and we wrote a web shop in three months.");
        assertThat(paragraphs[1]).isEqualTo("We added unit tests for the most important parts. "
                + "I also wrote a short guide for new testers.");
        assertThat(paragraphs[2]).isEqualTo("I learned to test my code early.");
    }

    @Test
    void longAnswerIsCutToWordBudgetAndGetsTrimTip() {
        StringBuilder builder = new StringBuilder();
        for (int i = 0; i < 40; i++) {
            builder.append("Sentence number ").append(i)
                    .append(" explains one more fact about my project work in detail. ");
        }
        String answer = builder.toString().trim();

        FeedbackResult result = service.evaluate(QUESTION, answer);

        assertThat(result.lengthScore()).isBetween(1, 5);
        assertThat(result.suggestions()).anyMatch(tip -> tip.toLowerCase(Locale.ROOT).contains("cut the answer"));
        int betterWords = result.betterAnswer().trim().split("\\s+").length;
        assertThat(betterWords).isLessThanOrEqualTo(165);
    }

    @Test
    void fillerWordsLowerClarityAndAreRemoved() {
        FeedbackResult clean = service.evaluate(QUESTION,
                "I planned the work, I split the tasks, and I reported the result every Friday to my manager.");
        FeedbackResult withFillers = service.evaluate(QUESTION,
                "Um, basically I planned the work, I split the tasks, and I reported the result every Friday to my manager.");

        assertThat(withFillers.clarityScore()).isLessThan(clean.clarityScore());
        assertThat(withFillers.suggestions()).anyMatch(tip -> tip.contains("filler"));
    }

    @Test
    void sameAnswerGivesSameResult() {
        String answer = "I am a software tester with three years of experience. I write test plans and I report bugs clearly.";

        FeedbackResult first = service.evaluate(QUESTION, answer);
        FeedbackResult second = service.evaluate(QUESTION, answer);

        assertThat(second).isEqualTo(first);
    }

    @Test
    void scoresStayInRangeForManyInputs() {
        List<String> answers = List.of(
                "I am a nurse and I like helping people every day at work.",
                "First I listened to the customer because the problem was serious. Then I fixed it and learned to check twice.",
                "word ".repeat(300).trim(),
                "Why? Because. So then. First next after finally. Result. Learned.",
                "I, um, actually, basically, honestly, literally, you know, led a team.");
        for (String answer : answers) {
            FeedbackResult result = service.evaluate(QUESTION, answer);
            assertThat(result.clarityScore()).isBetween(1, 10);
            assertThat(result.structureScore()).isBetween(1, 10);
            assertThat(result.lengthScore()).isBetween(1, 10);
            assertThat(result.suggestions()).isNotEmpty();
            assertThat(result.suggestions().size()).isLessThanOrEqualTo(5);
            assertThat(result.betterAnswer()).isNotBlank();
        }
    }
}
