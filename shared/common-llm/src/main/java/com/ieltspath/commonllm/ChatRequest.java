package com.ieltspath.commonllm;

import java.time.Duration;

/**
 * Technical chat options. The caller owns prompt semantics and purpose names.
 *
 * @param maxTokensOverride output budget of this call; null keeps the endpoint's
 * @param timeout           how long to wait for this reply; null keeps the endpoint's
 * @param retryTransient    ask once more, through the shared retry, when the provider answers 5xx or the connection fails.
 *                          A completion has no side effect, so repeating it is safe, but it is paid for again: off unless
 *                          the caller asks. A 429 is never asked again, because it means the quota is gone.
 */
public record ChatRequest(String purpose, String systemPrompt, String userPrompt,
                          boolean jsonMode, Integer maxTokensOverride, Duration timeout, boolean retryTransient) {
    public ChatRequest {
        if (purpose == null || purpose.isBlank()) throw new IllegalArgumentException("LLM purpose is required");
        if (maxTokensOverride != null && maxTokensOverride <= 0)
            throw new IllegalArgumentException("LLM token budget must be positive");
        if (timeout != null && (timeout.isZero() || timeout.isNegative()))
            throw new IllegalArgumentException("LLM timeout must be positive");
    }
    /** A call with the endpoint's own timeout and a single request. */
    public ChatRequest(String purpose, String systemPrompt, String userPrompt, boolean jsonMode, Integer maxTokensOverride) {
        this(purpose, systemPrompt, userPrompt, jsonMode, maxTokensOverride, null, false);
    }
    @Override public String toString() { return "ChatRequest[purpose=" + purpose + ", jsonMode=" + jsonMode + "]"; }
}
