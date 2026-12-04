package com.ieltspath.content.application.result;

/** The author's daily allowance of AI generation requests: the limit, what was used and what is left. */
public record AiDraftAllowanceResult(int limit, int used, int remaining) {}
