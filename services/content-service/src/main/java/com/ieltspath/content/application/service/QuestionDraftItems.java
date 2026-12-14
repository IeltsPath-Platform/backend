package com.ieltspath.content.application.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.JsonNodeFactory;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.ieltspath.content.domain.vo.QuestionDifficulty;
import com.ieltspath.content.domain.vo.QuestionType;

import java.util.List;
import java.util.Locale;

/**
 * The stored shape of a question draft item and how it relates to the plain question a model writes. A candidate has
 * {@code stem}, {@code explanation}, {@code options}, {@code correct}, {@code distractors} or {@code accepted}; a stored
 * item has the answer spec the approval step hands to the question use case, built here and never copied from a model.
 */
public final class QuestionDraftItems {

    private static final JsonNodeFactory NODES = JsonNodeFactory.instance;

    private QuestionDraftItems() {
    }

    /** Lower case with runs of whitespace folded to one space, so two stems that differ only in layout match. */
    public static String normalize(String stem) {
        return stem == null ? "" : stem.strip().replaceAll("\\s+", " ").toLowerCase(Locale.ROOT);
    }

    /** The stored item of a candidate that passed {@link QuestionDraftValidator}. */
    public static ObjectNode toItem(JsonNode candidate, QuestionType type, QuestionDifficulty difficulty) {
        ObjectNode item = NODES.objectNode();
        item.put("stem", candidate.path("stem").asText().trim());
        item.put("explanation", candidate.path("explanation").asText().trim());
        item.put("difficulty", difficulty.name());
        if (type == QuestionType.ESSAY) {
            String hint = candidate.path("hint").asText("").trim();
            if (!hint.isEmpty()) item.put("hint", hint);
            item.set("options", NODES.arrayNode());
            item.set("answerSpec", ShortWritingDrafts.spec(candidate));
            return item;
        }
        JsonNode point = candidate.get("knowledgePointId");
        if (point != null && point.isTextual() && !point.asText().isBlank()) item.put("knowledgePointId", point.asText());
        JsonNode evidence = candidate.get("evidence");
        if (evidence != null && evidence.isTextual() && !evidence.asText().isBlank()) {
            item.put("evidence", evidence.asText().trim());
        }
        ArrayNode options = NODES.arrayNode();
        ObjectNode answerSpec = NODES.objectNode();
        if (QuestionDraftValidator.isChoice(type)) {
            int order = 1;
            for (JsonNode option : candidate.path("options")) {
                options.add(NODES.objectNode()
                        .put("optionKey", option.path("optionKey").asText())
                        .put("content", option.path("content").asText())
                        .put("sortOrder", order++));
            }
            answerSpec.put("type", "CHOICE");
            answerSpec.put("correct", candidate.path("correct").asText());
            JsonNode distractors = candidate.path("distractors");
            if (distractors.isObject() && distractors.size() > 0) {
                answerSpec.set("distractors", distractors);
            }
        } else {
            answerSpec.put("type", "FILL");
            answerSpec.set("accepted", candidate.path("accepted"));
        }
        item.set("options", options);
        item.set("answerSpec", answerSpec);
        return item;
    }

    /** A stored item turned back into the candidate form, so an edit can be checked by the same rules. */
    public static ObjectNode toCandidate(JsonNode item) {
        ObjectNode candidate = NODES.objectNode();
        candidate.put("stem", item.path("stem").asText());
        candidate.put("explanation", item.path("explanation").asText());
        candidate.set("options", item.path("options").deepCopy());
        JsonNode answerSpec = item.path("answerSpec");
        if (answerSpec.has("correct")) candidate.set("correct", answerSpec.get("correct"));
        if (answerSpec.has("distractors")) candidate.set("distractors", answerSpec.get("distractors"));
        if (answerSpec.has("accepted")) candidate.set("accepted", answerSpec.get("accepted"));
        if (item.path("hint").isTextual()) candidate.put("hint", item.get("hint").asText());
        for (String field : List.of("format", "minWords", "maxWords", "chartFacts", "checklist")) {
            if (answerSpec.has(field)) candidate.set(field, answerSpec.get(field).deepCopy());
        }
        if (item.path("evidence").isTextual()) candidate.put("evidence", item.get("evidence").asText());
        if (item.path("knowledgePointId").isTextual()) candidate.put("knowledgePointId", item.get("knowledgePointId").asText());
        return candidate;
    }
}
