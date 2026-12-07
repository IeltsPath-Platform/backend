package com.ieltspath.content.application.service;

import com.fasterxml.jackson.databind.JsonNode;

import java.util.HashSet;
import java.util.Set;

/**
 * The answer spec of a short writing prompt ({@code "task":"SHORT"}): a few sentences judged against a checklist
 * instead of a band. It has no {@code passBand}; every checklist item names one knowledge point of the question, and the
 * checklist names at most {@link #MAX_KNOWLEDGE_POINTS} different ones.
 */
public final class ShortWritingSpec {
    public static final String TASK = "SHORT";
    /** A checklist covers at most this many different knowledge points, so one prompt stays about one thing. */
    public static final int MAX_KNOWLEDGE_POINTS = 4;
    public static final int MAX_CHART_FACTS = 2000;
    private static final Set<String> FORMATS = Set.of("PARAGRAPH", "REWRITE", "CORRECT", "OUTLINE", "COMPLETE");

    private ShortWritingSpec() {}

    public static boolean isShort(JsonNode spec) {
        return spec != null && "ESSAY".equals(spec.path("type").asText())
                && TASK.equals(spec.path("task").asText());
    }

    /**
     * Whether the spec is a complete short writing prompt. {@code questionKnowledgePointCodes} are the codes of the
     * knowledge points the question is mapped to; every checklist item must name one of them. Null skips that
     * membership check, for a caller that only has the spec.
     */
    public static boolean valid(JsonNode spec, Set<String> questionKnowledgePointCodes) {
        if (!isShort(spec) || !FORMATS.contains(spec.path("format").asText())) return false;
        JsonNode min = spec.path("minWords");
        JsonNode max = spec.path("maxWords");
        if (!min.isIntegralNumber() || !max.isIntegralNumber() || !min.canConvertToInt() || !max.canConvertToInt()
                || min.intValue() < 1 || min.intValue() > max.intValue()) return false;
        JsonNode facts = spec.path("chartFacts");
        if (!facts.isMissingNode() && !facts.isNull()
                && (!facts.isTextual() || facts.asText().length() > MAX_CHART_FACTS)) return false;
        return validChecklist(spec.path("checklist"), questionKnowledgePointCodes);
    }

    private static boolean validChecklist(JsonNode checklist, Set<String> questionKnowledgePointCodes) {
        if (!checklist.isArray() || checklist.isEmpty()) return false;
        Set<String> itemCodes = new HashSet<>();
        Set<String> knowledgePoints = new HashSet<>();
        for (JsonNode item : checklist) {
            String code = text(item, "code");
            String criterion = text(item, "criterion");
            String knowledgePoint = text(item, "knowledgePointCode");
            if (code == null || criterion == null || knowledgePoint == null || !itemCodes.add(code)) return false;
            if (questionKnowledgePointCodes != null && !questionKnowledgePointCodes.contains(knowledgePoint)) return false;
            knowledgePoints.add(knowledgePoint);
        }
        return knowledgePoints.size() <= MAX_KNOWLEDGE_POINTS;
    }

    /** The trimmed text of a field, or null when it is missing, not text, or blank. */
    private static String text(JsonNode node, String field) {
        JsonNode value = node.path(field);
        if (!value.isTextual() || value.asText().isBlank()) return null;
        return value.asText().trim();
    }
}
