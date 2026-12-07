package com.ieltspath.content.infrastructure.persistence.adapter;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;

import java.util.Map;
import java.util.UUID;

/**
 * Adds a {@code knowledgePointId} to every checklist item of a short writing answer spec, resolved from the item's
 * {@code knowledgePointCode} among the knowledge points the question version is mapped to. The authored spec only names
 * codes; Learning keeps evidence by id. A code that is not one of the question's own points gets no id, so it can never
 * point at a knowledge point the question does not measure. Any other spec is returned untouched.
 */
final class ShortChecklistResolver {
    private static final ObjectMapper JSON = new ObjectMapper();

    private ShortChecklistResolver() {}

    /**
     * @param answerSpecJson the stored spec
     * @param idByCode       the ids of the question version's knowledge points, keyed by their code
     */
    static String withKnowledgePointIds(String answerSpecJson, Map<String, UUID> idByCode) {
        if (answerSpecJson == null || !answerSpecJson.contains("\"SHORT\"")) return answerSpecJson;
        try {
            JsonNode spec = JSON.readTree(answerSpecJson);
            if (spec == null || !spec.isObject() || !"SHORT".equals(spec.path("task").asText())
                    || !spec.path("checklist").isArray()) return answerSpecJson;
            for (JsonNode item : spec.get("checklist")) {
                if (!item.isObject()) continue;
                UUID id = idByCode.get(item.path("knowledgePointCode").asText(""));
                if (id != null) ((ObjectNode) item).put("knowledgePointId", id.toString());
            }
            return JSON.writeValueAsString(spec);
        } catch (java.io.IOException unreadable) {
            return answerSpecJson;
        }
    }

    /** Whether the stored spec may be a short writing prompt, so the caller knows to look up knowledge point codes. */
    static boolean mayBeShort(String answerSpecJson) {
        return answerSpecJson != null && answerSpecJson.contains("\"SHORT\"");
    }
}
