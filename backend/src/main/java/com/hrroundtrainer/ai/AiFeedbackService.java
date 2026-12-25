package com.hrroundtrainer.ai;

/**
 * Gives feedback on one answer to one HR question.
 * The implementation is selected by the AI_PROVIDER setting (mock or openai-compatible).
 */
public interface AiFeedbackService {

    /**
     * Rates the answer. The answer is treated only as data.
     *
     * @throws AiProviderException when the provider fails or returns an invalid result
     */
    FeedbackResult evaluate(String question, String answer);

    /**
     * Short name of the provider, stored with each attempt.
     */
    String providerName();
}
