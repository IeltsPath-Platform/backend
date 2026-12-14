package com.ieltspath.content.application.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.ieltspath.content.application.port.BankQuestion;
import com.ieltspath.content.application.port.ContentGenerationException;
import com.ieltspath.content.application.result.SectionQuestionRules;
import com.ieltspath.content.domain.vo.QuestionDifficulty;
import com.ieltspath.content.domain.vo.QuestionType;
import com.ieltspath.content.domain.vo.Skill;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.regex.Pattern;
import java.util.Set;
import java.util.TreeMap;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Reads the reply of the model to a source question prompt and keeps the questions that pass: the rules every question
 * of a section must pass, and the rules only a model-written question has to meet. Those are the evidence quote, which
 * must be in the source, and the number of options of a choice question. An author who edits a question later is held
 * to the first set only, so a question can be reworded without a quote the model would have to supply again.
 */
final class SourceQuestionWriter {
    private static final int MIN_EVIDENCE_WORDS = 3;
    private static final String[] TRUE_FALSE_KEYS = {"TRUE", "FALSE", "NOT_GIVEN"};
    private static final String[] TRUE_FALSE_LABELS = {"True", "False", "Not Given"};
    /** An option that only makes sense where it stands. */
    private static final Pattern POSITION_BOUND = Pattern.compile("(?i)\\babove\\b|\\bboth [a-f] and [a-f]\\b");

    /**
     * What the reply is read against: the source, the questions already there, how many are wanted, and the knowledge
     * points and error codes the model was offered. With {@code bank}, a question is also held against the bank of the
     * knowledge point the model gave it.
     */
    record Context(QuestionType type, Skill skill, String source, List<KnownQuestion> existing, int count,
                   List<UUID> pointIds, Set<String> errorCodes, Function<Set<UUID>, List<BankQuestion>> bank) {
        Context(QuestionType type, Skill skill, String source, List<KnownQuestion> existing, int count,
                List<UUID> pointIds, Set<String> errorCodes) {
            this(type, skill, source, existing, count, pointIds, errorCodes, null);
        }

        Context(QuestionType type, Skill skill, String source, List<KnownQuestion> existing, int count) {
            this(type, skill, source, existing, count, List.of(), Set.of());
        }
    }

    /** The kept questions as stored draft items, the rejected ones with their reason, and how many the reply held. */
    record Written(ArrayNode accepted, ArrayNode rejected, int received, Map<String, Integer> reasons) {
    }

    private final ObjectMapper json;
    private final SectionQuestionRules rules;

    SourceQuestionWriter(ObjectMapper json, SectionQuestionRules rules) {
        this.json = json;
        this.rules = rules;
    }

    Written write(String reply, Context context) {
        JsonNode candidates = candidates(reply);
        ArrayNode accepted = json.createArrayNode();
        ArrayNode rejected = json.createArrayNode();
        Map<String, Integer> reasons = new TreeMap<>();
        List<KnownQuestion> kept = new ArrayList<>();
        // Where the first answer goes; 12 divides evenly into three and into four options.
        int offset = Math.floorMod(Objects.hashCode(reply), 12);
        List<JsonNode> read = new ArrayList<>();
        candidates.forEach(candidate -> read.add(prepared(candidate, context)));
        Map<UUID, List<KnownQuestion>> banked = bankOf(read, context);
        for (int index = 0; index < read.size(); index++) {
            JsonNode candidate = read.get(index);
            String reason = reason(candidate, context, kept, banked);
            if (reason == null && accepted.size() < context.count()) {
                if (context.type() == QuestionType.MULTIPLE_CHOICE) {
                    moveCorrect((ObjectNode) candidate, (offset + accepted.size()) % candidate.path("options").size());
                }
                ObjectNode stored = QuestionDraftItems.toItem(candidate, context.type(), QuestionDifficulty.MEDIUM);
                stored.put("itemId", UUID.randomUUID().toString());
                accepted.add(stored);
                kept.add(KnownQuestion.ofCandidate(candidate));
            } else if (reason != null) {
                rejected.add(json.createObjectNode().put("index", index).put("reason", reason));
                reasons.merge(reason.contains(":") ? reason.substring(0, reason.indexOf(':')) : reason, 1, Integer::sum);
            }
        }
        return new Written(accepted, rejected, candidates.size(), reasons);
    }

    /** The bank of every knowledge point the reply names, read once. */
    private static Map<UUID, List<KnownQuestion>> bankOf(List<JsonNode> candidates, Context context) {
        if (context.bank() == null) return Map.of();
        Set<UUID> points = candidates.stream().map(candidate -> candidate.path("knowledgePointId").asText(""))
                .filter(id -> !id.isEmpty()).map(UUID::fromString).collect(Collectors.toSet());
        return points.isEmpty() ? Map.of() : QuestionDuplicates.knownByPoint(context.bank().apply(points));
    }

    private String reason(JsonNode candidate, Context context, List<KnownQuestion> kept,
                          Map<UUID, List<KnownQuestion>> banked) {
        String shared = SectionQuestionChecks.reason(candidate, context.type(), context.source(), context.existing(), kept,
                rules.duplicateThreshold(), rules.sameAnswerThreshold(), rules.maxAnswerWords(),
                rules.maxCopiedWords(), rules.maxStemChars());
        if (shared != null) return shared;
        if (context.type() == QuestionType.MULTIPLE_CHOICE
                && candidate.path("options").size() != SourceQuestionPromptBuilder.choiceOptionCount(context.skill())) {
            return "BAD_OPTION_COUNT";
        }
        if (!isNotGiven(candidate, context.type()) && !evidenceInSource(candidate, context.source())) {
            return "EVIDENCE_NOT_IN_SOURCE";
        }
        String point = candidate.path("knowledgePointId").asText("");
        if (!point.isEmpty() && QuestionDuplicates.inBank(KnownQuestion.ofCandidate(candidate),
                banked.getOrDefault(UUID.fromString(point), List.of()), context.type(), rules.duplicateThreshold())) {
            return "DUPLICATE_STEM";
        }
        return null;
    }

    private static boolean isNotGiven(JsonNode candidate, QuestionType type) {
        return type == QuestionType.TRUE_FALSE_NOT_GIVEN && "NOT_GIVEN".equals(candidate.path("correct").asText());
    }

    private static boolean evidenceInSource(JsonNode candidate, String source) {
        JsonNode evidence = candidate.get("evidence");
        if (evidence == null || !evidence.isTextual()) return false;
        String normalized = QuestionSimilarity.normalize(evidence.asText());
        return !normalized.isBlank() && normalized.split(" ").length >= MIN_EVIDENCE_WORDS
                && SectionQuestionChecks.containsWords(source, evidence.asText());
    }

    /**
     * Takes out what the model was not asked for, and sets the three fixed options of a true/false/not-given question.
     * A not-given answer has nothing in the source to quote, so it keeps no evidence.
     */
    private JsonNode prepared(JsonNode candidate, Context context) {
        if (!candidate.isObject()) return candidate;
        QuestionType type = context.type();
        ObjectNode copy = ((ObjectNode) candidate).deepCopy();
        keepOfferedCodes(copy, context.errorCodes());
        copy.remove("knowledgePointId");
        UUID point = pointOf(copy.path("knowledge"), context.pointIds());
        if (point != null) copy.put("knowledgePointId", point.toString());
        if (type == QuestionType.TRUE_FALSE_NOT_GIVEN && copy.path("options").isArray()) {
            ArrayNode options = json.createArrayNode();
            for (int i = 0; i < TRUE_FALSE_KEYS.length; i++) {
                options.add(json.createObjectNode().put("optionKey", TRUE_FALSE_KEYS[i]).put("content", TRUE_FALSE_LABELS[i]));
            }
            copy.set("options", options);
        }
        if (isNotGiven(copy, type)) copy.remove("evidence");
        return copy;
    }

    /**
     * Keeps a code only when the model was offered it and it sits on a wrong option. The question itself is still sound
     * without it, so a code that does not fit is dropped and never costs the question.
     */
    private static void keepOfferedCodes(ObjectNode question, Set<String> offered) {
        JsonNode given = question.remove("distractors");
        if (given == null || !given.isObject() || offered.isEmpty()) return;
        Set<String> wrongKeys = new HashSet<>();
        question.path("options").forEach(option -> wrongKeys.add(option.path("optionKey").asText()));
        wrongKeys.remove(question.path("correct").asText());
        ObjectNode kept = question.objectNode();
        given.properties().forEach(entry -> {
            if (wrongKeys.contains(entry.getKey()) && offered.contains(entry.getValue().asText(""))) kept.set(entry.getKey(), entry.getValue());
        });
        if (!kept.isEmpty()) question.set("distractors", kept);
    }

    /**
     * Trades places between the correct option and the one at {@code position}, because a model tends to put every answer
     * first. A question whose explanation names either letter, or with an option tied to its place, stays as written.
     */
    private static void moveCorrect(ObjectNode question, int position) {
        JsonNode options = question.path("options");
        String correct = question.path("correct").asText();
        ObjectNode right = null;
        for (JsonNode option : options) {
            if (POSITION_BOUND.matcher(option.path("content").asText()).find()) return;
            if (correct.equals(option.path("optionKey").asText())) right = (ObjectNode) option;
        }
        ObjectNode other = (ObjectNode) options.get(position);
        String target = other.path("optionKey").asText();
        if (right == null || target.equals(correct)) return;
        Pattern named = Pattern.compile("(?<![\\p{L}\\p{M}\\p{N}])(" + Pattern.quote(correct) + "|" + Pattern.quote(target)
                + ")(?![\\p{L}\\p{M}\\p{N}])");
        if (named.matcher(question.path("explanation").asText()).find()) return;
        JsonNode content = right.get("content");
        right.set("content", other.get("content"));
        other.set("content", content);
        question.put("correct", target);
        // A code belongs to the wrong option it describes, so it moves with it.
        if (question.get("distractors") instanceof ObjectNode codes && codes.has(target)) {
            codes.set(correct, codes.remove(target));
        }
    }

    /** The knowledge point behind a label the model gave, or null when it gave none or one it was not offered. */
    private static UUID pointOf(JsonNode label, List<UUID> pointIds) {
        if (!label.isTextual()) return null;
        for (int index = 0; index < pointIds.size(); index++) {
            if (SourceQuestionPromptBuilder.label(index).equalsIgnoreCase(label.asText().strip())) return pointIds.get(index);
        }
        return null;
    }

    /** Tolerates code fences or prose around the JSON object. */
    private JsonNode candidates(String text) {
        String body = text == null ? "" : text;
        int first = body.indexOf('{'), last = body.lastIndexOf('}');
        if (first < 0 || last <= first) {
            throw new ContentGenerationException(ContentGenerationException.INVALID_REPLY, "Phản hồi của AI không phải JSON hợp lệ");
        }
        try {
            JsonNode items = json.readTree(body.substring(first, last + 1)).path("items");
            if (!items.isArray()) {
                throw new ContentGenerationException(ContentGenerationException.INVALID_REPLY, "Phản hồi của AI không có danh sách câu hỏi");
            }
            return items;
        } catch (JsonProcessingException invalid) {
            throw new ContentGenerationException(ContentGenerationException.INVALID_REPLY, "Phản hồi của AI không phải JSON hợp lệ");
        }
    }
}
