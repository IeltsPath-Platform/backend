package com.ieltspath.commonllm;

/**
 * Provider text and optional usage. The caller parses the text according to its own contract. {@code reasoningTokens} is the
 * part of the output spent on thinking, and {@code finishReason} says why the model stopped; both are null when not reported.
 */
public record ChatReply(String content, Long inputTokens, Long outputTokens, String model, Long reasoningTokens,
                        String finishReason) {
    public ChatReply(String content, Long inputTokens, Long outputTokens, String model) {
        this(content, inputTokens, outputTokens, model, null, null);
    }
    @Override public String toString() { return "ChatReply[model=" + model + "]"; }
}
