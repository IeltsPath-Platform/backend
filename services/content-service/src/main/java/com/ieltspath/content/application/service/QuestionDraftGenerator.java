package com.ieltspath.content.application.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.ieltspath.content.application.command.QuestionDraftRequest;
import com.ieltspath.content.application.port.AiDraftGenerator;
import com.ieltspath.content.application.port.BankQuestion;
import com.ieltspath.content.application.port.ContentGenerationException;
import com.ieltspath.content.application.port.ContentGenerationPort;
import com.ieltspath.content.application.port.QuestionStemReader;
import com.ieltspath.content.application.result.GenerationOutcome;
import com.ieltspath.content.application.result.GenerationReply;
import com.ieltspath.content.application.result.SectionQuestionRules;
import com.ieltspath.content.domain.aggregate.ErrorType;
import com.ieltspath.content.domain.aggregate.KnowledgePoint;
import com.ieltspath.content.domain.repository.ErrorTypeRepository;
import com.ieltspath.content.domain.repository.KnowledgePointRepository;
import com.ieltspath.content.domain.repository.KnowledgePrerequisiteRepository;
import com.ieltspath.content.domain.aggregate.AiDraft;
import com.ieltspath.content.domain.vo.ContentStatus;
import com.ieltspath.content.domain.vo.QuestionType;
import com.ieltspath.content.domain.vo.DraftKind;
import com.ieltspath.content.application.port.QuestionDraftLimits;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.stream.Collectors;

/**
 * Asks the model for questions on one knowledge point and keeps only the ones that pass the shape check. Rejected
 * items are recorded with their reason, so the author sees what was dropped and why.
 */
@Component
public class QuestionDraftGenerator implements AiDraftGenerator {

    private static final Logger log = LoggerFactory.getLogger(QuestionDraftGenerator.class);
    /** Questions of the knowledge point shown to the model so that it does not repeat them. */
    private static final int MAX_SHOWN_STEMS = 30;

    private final ContentGenerationPort model;
    private final KnowledgePointRepository knowledgePoints;
    private final KnowledgePrerequisiteRepository prerequisites;
    private final ErrorTypeRepository errorTypes;
    private final QuestionStemReader stems;
    private final ObjectMapper json;
    private final QuestionDraftLimits limits;
    private final SourceQuestionWriter sourceWriter;

    public QuestionDraftGenerator(ContentGenerationPort model, KnowledgePointRepository knowledgePoints,
                                  KnowledgePrerequisiteRepository prerequisites, ErrorTypeRepository errorTypes,
                                  QuestionStemReader stems, ObjectMapper json, QuestionDraftLimits limits,
                                  SectionQuestionRules sourceRules) {
        this.model = model;
        this.knowledgePoints = knowledgePoints;
        this.prerequisites = prerequisites;
        this.errorTypes = errorTypes;
        this.stems = stems;
        this.json = json;
        this.limits = limits;
        this.sourceWriter = new SourceQuestionWriter(json, sourceRules);
    }

    @Override
    public DraftKind kind() {
        return DraftKind.QUESTIONS;
    }

    @Override
    public GenerationOutcome generate(AiDraft draft) {
        QuestionDraftRequest request = readRequest(draft.getRequestJson());
        KnowledgePoint point = knowledgePoints.findById(request.knowledgePointId())
                .filter(found -> found.getStatus() == ContentStatus.ACTIVE)
                .orElseThrow(() -> new ContentGenerationException(ContentGenerationException.FAILED,
                        "Điểm kiến thức không còn khả dụng"));

        if (request.source() != null) {
            return generateFromSource(request, point, draft);
        }

        if (request.questionType() == QuestionType.ESSAY) {
            return generateShortWriting(request, point);
        }

        List<ErrorType> codes = errorTypes.findApprovedActive();
        Set<String> activeCodes = codes.stream().map(ErrorType::getCode).collect(Collectors.toSet());
        List<String> existingStems = stems.stemsOf(point.getId());
        GenerationReply reply = model.generate(QuestionDraftPromptBuilder.build(point, learnedBefore(point), request,
                codes, existingStems));
        JsonNode candidates = candidates(reply.text());
        // The questions the point already has, and then those kept from this reply, so neither is repeated.
        List<KnownQuestion> known = QuestionDuplicates.known(stems.questionsOf(List.of(point.getId())));
        // A multiple choice stem may come back with other options; only the duplicate rule decides that.
        boolean choice = request.questionType() == QuestionType.MULTIPLE_CHOICE;
        Set<String> knownStems = choice ? new HashSet<>() : existingStems.stream().map(QuestionDraftItems::normalize)
                .collect(Collectors.toCollection(HashSet::new));

        ArrayNode accepted = json.createArrayNode();
        ArrayNode rejected = json.createArrayNode();
        int limit = Math.min(request.count(), limits.maxItemsPerRequest());
        for (int index = 0; index < candidates.size(); index++) {
            JsonNode candidate = withKnownDistractors(candidates.get(index), activeCodes);
            if (accepted.size() >= limit) {
                break;
            }
            KnownQuestion asked = KnownQuestion.ofCandidate(candidate);
            String reason = QuestionDuplicates.inLesson(asked, known, request.questionType()) ? "DUPLICATE_STEM"
                    : QuestionDraftValidator.rejectionReason(candidate, request.questionType(), activeCodes,
                    choice ? Set.of() : knownStems);
            if (reason == null) {
                knownStems.add(QuestionDraftItems.normalize(asked.stem()));
                known.add(asked);
                ObjectNode acceptedItem = QuestionDraftItems.toItem(candidate, request.questionType(), request.difficulty());
                acceptedItem.put("itemId", java.util.UUID.randomUUID().toString());
                accepted.add(acceptedItem);
            } else {
                rejected.add(json.createObjectNode().put("index", index).put("reason", reason));
            }
        }
        // Only the reasons are logged, never the reply: it may echo the prompt.
        log.info("Question draft for {}: {} items usable, {} rejected {}", point.getId(), accepted.size(),
                rejected.size(), reasonCounts(rejected));
        if (accepted.isEmpty()) {
            throw new ContentGenerationException(ContentGenerationException.INVALID_REPLY,
                    "Phản hồi của AI không có câu hỏi dùng được");
        }

        ObjectNode result = json.createObjectNode();
        result.put("revision", 0);
        result.set("items", accepted);
        result.set("rejected", rejected);
        return new GenerationOutcome(write(result), reply.model(), QuestionDraftPromptBuilder.VERSION);
    }

    /** Short writing tasks: the model writes prompt, hint, model answer and checklist; the author chose the rest. */
    private GenerationOutcome generateShortWriting(QuestionDraftRequest request, KnowledgePoint point) {
        List<String> existingStems = ShortWritingDrafts.existingStems(stems, request);
        List<KnowledgePoint> lessonPoints = knowledgePoints.findByIds(request.shortWriting().points().stream()
                        .map(QuestionDraftRequest.ShortWriting.Point::id).toList()).stream()
                .sorted(Comparator.comparing(KnowledgePoint::getCode)).toList();
        GenerationReply reply = model.generate(ShortWritingPromptBuilder.build(point, learnedBefore(point), lessonPoints,
                request, existingStems));
        JsonNode candidates = candidates(reply.text());
        List<String> allKnown = new java.util.ArrayList<>(existingStems);
        ArrayNode accepted = json.createArrayNode();
        ArrayNode rejected = json.createArrayNode();
        int limit = Math.min(request.count(), ShortWritingDrafts.MAX_COUNT);
        for (int index = 0; index < candidates.size() && accepted.size() < limit; index++) {
            ObjectNode candidate = candidates.get(index).isObject()
                    ? ((ObjectNode) candidates.get(index)).deepCopy() : json.createObjectNode();
            // The format and word range are the author's choice, never the model's.
            candidate.put("format", request.shortWriting().format());
            candidate.put("minWords", request.shortWriting().minWords());
            candidate.put("maxWords", request.shortWriting().maxWords());
            String stem = candidate.path("stem").asText();
            String reason = QuestionSimilarity.nearDuplicate(stem, allKnown) ? "DUPLICATE_STEM"
                    : ShortWritingDrafts.rejectionReason(candidate, request, Set.of(),
                    ShortWritingDrafts.MIN_GENERATED_ITEMS, ShortWritingDrafts.MAX_GENERATED_ITEMS);
            if (reason == null) {
                allKnown.add(stem);
                ObjectNode item = QuestionDraftItems.toItem(candidate, request.questionType(), request.difficulty());
                item.put("itemId", java.util.UUID.randomUUID().toString());
                accepted.add(item);
            } else {
                rejected.add(json.createObjectNode().put("index", index).put("reason", reason));
            }
        }
        log.info("Short writing draft for {}: {} items usable, {} rejected {}", point.getId(), accepted.size(),
                rejected.size(), reasonCounts(rejected));
        if (accepted.isEmpty()) {
            throw new ContentGenerationException(ContentGenerationException.INVALID_REPLY,
                    "Phản hồi của AI không có câu hỏi dùng được");
        }
        ObjectNode result = json.createObjectNode();
        result.put("revision", 0);
        result.set("items", accepted);
        result.set("rejected", rejected);
        return new GenerationOutcome(write(result), reply.model(), ShortWritingPromptBuilder.VERSION);
    }

    /**
     * Questions written from a passage or transcript of the lesson: the source and the knowledge point to practise reach
     * the model, and every question is held to the rules of a question written from a source.
     */
    private GenerationOutcome generateFromSource(QuestionDraftRequest request, KnowledgePoint point, AiDraft draft) {
        var source = request.source();
        List<String> existingStems = stems.stemsOf(point.getId());
        List<BankQuestion> bank = stems.questionsOf(List.of(point.getId()));
        com.fasterxml.jackson.databind.node.ArrayNode shown = json.createArrayNode();
        existingStems.stream().limit(MAX_SHOWN_STEMS).forEach(stem -> shown.addObject().put("stem", stem));
        String description = point.getDescription() == null ? "" : point.getDescription().strip();
        String focus = point.getName() + (description.isEmpty() ? "" : ": " + description)
                + QuestionDraftPromptBuilder.learnerLines(point).stream().map(line -> "\n" + line).collect(Collectors.joining());
        int count = Math.min(request.count(), limits.maxItemsPerRequest());
        List<ErrorType> codes = WrongOptionCodes.offered(errorTypes, point.getSkill(), request.questionType());
        GenerationReply reply = model.generate(SourceQuestionPromptBuilder.build(json,
                new SourceQuestionPromptBuilder.Request(source.type(), source.text(), null, request.instructions(),
                        point.getSkill(), request.questionType(), count, focus, null), shown, codes));
        SourceQuestionWriter.Written written = sourceWriter.write(reply.text(), new SourceQuestionWriter.Context(
                request.questionType(), point.getSkill(), source.text(),
                QuestionDuplicates.known(bank), count, List.of(),
                codes.stream().map(ErrorType::getCode).collect(Collectors.toSet())));
        // Only ids, counts and reason codes are logged: the source and the reply may carry what the author did not mean to share.
        log.info("Lesson question draft {}: {} received, {} kept, rejected by reason {}", draft.getId(),
                written.received(), written.accepted().size(), written.reasons());
        if (written.accepted().isEmpty()) {
            throw new ContentGenerationException("NO_USABLE_ITEMS", "Phản hồi của AI không có câu hỏi dùng được");
        }
        ObjectNode result = json.createObjectNode();
        result.put("requested", request.count());
        result.put("revision", 0);
        result.set("items", written.accepted());
        result.set("rejected", written.rejected());
        return new GenerationOutcome(write(result), reply.model(), SourceQuestionPromptBuilder.VERSION);
    }

    /** The active points directly before this one, by code so the same point always gives the same prompt. */
    private List<KnowledgePoint> learnedBefore(KnowledgePoint point) {
        return knowledgePoints.findByIds(prerequisites.findPrerequisiteIds(point.getId())).stream()
                .filter(known -> known.getStatus() == ContentStatus.ACTIVE)
                .sorted(Comparator.comparing(KnowledgePoint::getCode)).toList();
    }

    /** Accepts a bare array or an object with "items", and tolerates code fences or prose around the JSON. */
    private JsonNode candidates(String text) {
        String body = text == null ? "" : text;
        int start = body.indexOf('{');
        int end = body.lastIndexOf('}');
        if (start < 0 || end <= start) {
            throw new ContentGenerationException(ContentGenerationException.INVALID_REPLY, "Phản hồi của AI không phải JSON hợp lệ");
        }
        try {
            JsonNode root = json.readTree(body.substring(start, end + 1));
            JsonNode items = root.path("items");
            if (!items.isArray()) {
                throw new ContentGenerationException(ContentGenerationException.INVALID_REPLY, "Phản hồi của AI không có câu hỏi nào");
            }
            return items;
        } catch (JsonProcessingException invalid) {
            throw new ContentGenerationException(ContentGenerationException.INVALID_REPLY, "Phản hồi của AI không phải JSON hợp lệ");
        }
    }

    /**
     * A wrong option that names a code outside the approved list loses that label and keeps its place: the question
     * itself is still sound, and the label only says what the learner's mistake is.
     */
    private ObjectNode withKnownDistractors(JsonNode candidate, Set<String> activeCodes) {
        ObjectNode copy = candidate.isObject() ? ((ObjectNode) candidate).deepCopy() : json.createObjectNode();
        JsonNode distractors = copy.path("distractors");
        if (!distractors.isObject()) {
            return copy;
        }
        ObjectNode known = json.createObjectNode();
        distractors.fields().forEachRemaining(entry -> {
            if (activeCodes.contains(entry.getValue().asText(""))) {
                known.set(entry.getKey(), entry.getValue());
            }
        });
        if (known.size() == distractors.size()) {
            return copy;
        }
        copy.remove("distractors");
        if (known.size() > 0) {
            copy.set("distractors", known);
        }
        return copy;
    }

    private static Map<String, Integer> reasonCounts(ArrayNode rejected) {
        Map<String, Integer> counts = new TreeMap<>();
        rejected.forEach(entry -> counts.merge(entry.path("reason").asText(), 1, Integer::sum));
        return counts;
    }

    private QuestionDraftRequest readRequest(String text) {
        try {
            return json.readValue(text, QuestionDraftRequest.class);
        } catch (JsonProcessingException invalid) {
            throw new ContentGenerationException(ContentGenerationException.FAILED, "Không đọc được yêu cầu đã lưu");
        }
    }

    private String write(JsonNode node) {
        try {
            return json.writeValueAsString(node);
        } catch (JsonProcessingException invalid) {
            throw new ContentGenerationException(ContentGenerationException.FAILED, "Không lưu được kết quả");
        }
    }
}
