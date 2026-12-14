package com.ieltspath.content.domain.vo;

/** A question whose skill the lesson does not teach; {@code skill} is null when the question has none. */
public record SkillMismatch(String questionCode, Skill skill) {}
