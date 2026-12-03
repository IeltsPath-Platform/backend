package com.ieltspath.community.application.command;

/** Which achievement the learner wants on the feed; every number on the card is taken from Learning, not from here. */
public record ShareAchievementCommand(String type, String code) {}
