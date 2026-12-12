package com.ieltspath.content.application.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.JsonNodeFactory;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.ieltspath.content.application.command.QuestionDraftRequest;
import com.ieltspath.content.application.port.QuestionStemReader;
import com.ieltspath.content.domain.aggregate.KnowledgePoint;
import com.ieltspath.content.domain.vo.CefrLevel;
import com.ieltspath.content.domain.vo.KnowledgePointKind;
import com.ieltspath.content.domain.vo.Skill;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * The rules of a short writing prompt that a model wrote or an author edited in a draft. A candidate holds the fields an
 * author sees (stem, hint, explanation, format, word range, chart facts, checklist); the stored answer spec is built
 * from them and checked by {@link ShortWritingSpec}, the same rules as publishing.
 */
public final class ShortWritingDrafts {

    /** A writing prompt takes the learner minutes, so a request asks for only a few. */
    public static final int MAX_COUNT = 3;
    public static final Set<String> FORMATS = Set.of("PARAGRAPH", "REWRITE", "CORRECT", "OUTLINE", "COMPLETE");
    public static final int MAX_HINT_CHARS = 500;
    public static final int MAX_CRITERION_CHARS = 500;
    /** How long the checklist of a generated prompt is; an author who edits it may keep any number. */
    public static final int MIN_GENERATED_ITEMS = 2;
    public static final int MAX_GENERATED_ITEMS = 4;

    private static final JsonNodeFactory NODES = JsonNodeFactory.instance;

    private ShortWritingDrafts() {
    }

    public record WordRange(int minWords, int maxWords) {
    }

    /** Short writing practises a Writing skill; grammar and vocabulary points keep choice and typed questions. */
    public static boolean allowedFor(KnowledgePoint point) {
        return point.getSkill() == Skill.WRITING && point.getKind() != KnowledgePointKind.GRAMMAR
                && point.getKind() != KnowledgePointKind.VOCABULARY;
    }

    /** The word range the request form starts with for a learner of this level. */
    public static WordRange defaultRange(CefrLevel level) {
        if (level == null) return new WordRange(20, 80);
        return switch (level) {
            case A1 -> new WordRange(15, 40);
            case A2 -> new WordRange(25, 60);
            case B1 -> new WordRange(40, 90);
            case B2 -> new WordRange(50, 120);
            default -> new WordRange(60, 150);
        };
    }

    /**
     * The stems a new writing task must not repeat: those of every point of the lesson its checklist may name, since the
     * same task under another point is still the same task to the learner. Those of the requested point come first.
     */
    public static List<String> existingStems(QuestionStemReader reader, QuestionDraftRequest request) {
        LinkedHashSet<String> stems = new LinkedHashSet<>(reader.stemsOf(request.knowledgePointId()));
        request.shortWriting().points().forEach(point -> stems.addAll(reader.stemsOf(point.id())));
        return new ArrayList<>(stems);
    }

    /** The answer spec of a candidate. A code left blank or used twice is replaced, so codes stay unique. */
    public static ObjectNode spec(JsonNode candidate) {
        ObjectNode spec = NODES.objectNode();
        spec.put("type", "ESSAY");
        spec.put("task", ShortWritingSpec.TASK);
        spec.put("format", candidate.path("format").asText(""));
        spec.set("minWords", candidate.path("minWords").deepCopy());
        spec.set("maxWords", candidate.path("maxWords").deepCopy());
        String facts = candidate.path("chartFacts").asText("").trim();
        if (!facts.isEmpty()) spec.put("chartFacts", facts);
        ArrayNode checklist = spec.putArray("checklist");
        Set<String> used = new HashSet<>();
        int number = 0;
        for (JsonNode item : candidate.path("checklist")) {
            number++;
            String code = item.path("code").asText("").trim();
            while (code.isEmpty() || !used.add(code)) code = "C" + number++;
            ObjectNode entry = checklist.addObject();
            entry.put("code", code);
            entry.put("knowledgePointCode", item.path("knowledgePointCode").asText("").trim());
            entry.put("criterion", item.path("criterion").asText("").trim());
            if (item.path("required").isBoolean() && !item.path("required").asBoolean()) entry.put("required", false);
        }
        return spec;
    }

    /**
     * @param knownStems normalised stems of the questions the knowledge point already has and of the items already kept
     * @return a reason code, or null when the candidate is usable
     */
    public static String rejectionReason(JsonNode candidate, QuestionDraftRequest request, Set<String> knownStems,
                                         int minItems, int maxItems) {
        if (candidate == null || !candidate.isObject()) return "NOT_AN_OBJECT";
        String stem = candidate.path("stem").asText("").trim();
        if (stem.isEmpty() || stem.length() > QuestionDraftValidator.MAX_STEM) return "BAD_STEM";
        if (knownStems.contains(QuestionDraftItems.normalize(stem))) return "DUPLICATE_STEM";
        if (candidate.path("explanation").asText("").isBlank()) return "NO_EXPLANATION";
        if (candidate.path("hint").asText("").trim().length() > MAX_HINT_CHARS) return "HINT_TOO_LONG";
        JsonNode checklist = candidate.path("checklist");
        if (!checklist.isArray() || checklist.size() < minItems || checklist.size() > maxItems) return "BAD_CHECKLIST";
        for (JsonNode item : checklist) {
            if (item.path("criterion").asText("").length() > MAX_CRITERION_CHARS) return "BAD_CHECKLIST";
        }
        ObjectNode spec = spec(candidate);
        var points = request.shortWriting().points();
        ShortWritingSpec.Problem problem = ShortWritingSpec.problem(spec,
                points.stream().map(QuestionDraftRequest.ShortWriting.Point::code).collect(Collectors.toSet()));
        if (problem != null) {
            return problem == ShortWritingSpec.Problem.SHAPE ? "BAD_WORD_RANGE" : "BAD_CHECKLIST";
        }
        // The prompt is asked for one knowledge point, so its checklist has to prove that point.
        String main = points.stream().filter(point -> point.id().equals(request.knowledgePointId()))
                .map(QuestionDraftRequest.ShortWriting.Point::code).findFirst().orElse(null);
        for (JsonNode item : spec.path("checklist")) {
            if (item.path("knowledgePointCode").asText().equals(main) && item.path("required").asBoolean(true)) return null;
        }
        return "CHECKLIST_MISSING_MAIN_POINT";
    }
}
