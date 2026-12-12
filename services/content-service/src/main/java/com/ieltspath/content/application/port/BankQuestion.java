package com.ieltspath.content.application.port;

import java.util.UUID;

/** One question of the bank under one knowledge point; options and answer spec are the stored JSON texts. */
public record BankQuestion(UUID knowledgePointId, String stem, String optionsJson, String answerSpecJson) {
}