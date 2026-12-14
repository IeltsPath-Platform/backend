package com.ieltspath.content.application.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.MissingNode;

import java.util.ArrayList;
import java.util.List;

/**
 * A question already in the section, or already kept from the same reply: its stem and the texts that answer it. Two
 * questions that ask for the same answer in similar words are one question asked twice.
 */
public record KnownQuestion(String stem, List<String> answers) {
    private static final ObjectMapper JSON = new ObjectMapper();

    public KnownQuestion {
        answers = answers == null ? List.of() : List.copyOf(answers);
    }

    /** A question as the section stores it: options and answer spec are the stored JSON texts. */
    public static KnownQuestion ofStored(String stem, String optionsJson, String answerSpecJson) {
        return new KnownQuestion(stem, answersOf(read(optionsJson), read(answerSpecJson)));
    }

    /** A question as the model wrote it, or as a draft keeps it: the options and the answer sit in the same object. */
    public static KnownQuestion ofCandidate(JsonNode candidate) {
        return new KnownQuestion(candidate.path("stem").asText(""), answersOf(candidate.path("options"), candidate));
    }

    /** Typed answers as they are, and for a choice question the text of the correct option, not its letter. */
    private static List<String> answersOf(JsonNode options, JsonNode spec) {
        List<String> answers = new ArrayList<>();
        spec.path("accepted").forEach(answer -> {
            if (answer.isTextual()) answers.add(answer.asText());
        });
        String correct = spec.path("correct").asText("");
        if (correct.isEmpty()) return answers;
        if (options.isArray()) {
            for (JsonNode option : options) {
                if (correct.equals(option.path("optionKey").asText())) answers.add(option.path("content").asText());
            }
        } else if (options.isObject() && options.hasNonNull(correct)) {
            answers.add(options.get(correct).asText());
        }
        return answers;
    }

    private static JsonNode read(String text) {
        if (text == null || text.isBlank()) return MissingNode.getInstance();
        try {
            return JSON.readTree(text);
        } catch (JsonProcessingException unreadable) {
            return MissingNode.getInstance();
        }
    }
}
