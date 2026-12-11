package com.ieltspath.content.application.result;

/**
 * Limits of questions written from a passage or transcript of a lesson. A source shorter than {@code shortWords} is
 * enough for only a few questions, so a request for more is refused.
 */
public record LessonSourceRules(int minWords, int shortWords, int shortMaxCount, int maxCount, int maxChars) {
}
