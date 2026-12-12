package com.ieltspath.content.application.usecase;

import com.ieltspath.content.application.exception.SectionDraftException.Kind;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.ieltspath.content.application.command.QuestionDraftItemPatch;
import com.ieltspath.content.application.command.QuestionDraftRequest;
import com.ieltspath.content.application.port.QuestionStemReader;
import com.ieltspath.content.application.exception.SectionDraftException;
import com.ieltspath.content.application.result.SectionQuestionRules;
import com.ieltspath.content.application.service.KnownQuestion;
import com.ieltspath.content.application.service.QuestionDraftItems;
import com.ieltspath.content.application.service.QuestionDuplicates;
import com.ieltspath.content.application.service.SectionQuestionChecks;
import com.ieltspath.content.application.service.QuestionDraftValidator;
import com.ieltspath.content.application.service.QuestionSimilarity;
import com.ieltspath.content.application.service.ShortWritingDrafts;
import com.ieltspath.content.domain.vo.QuestionType;
import com.ieltspath.content.domain.aggregate.AiDraft;
import com.ieltspath.content.domain.aggregate.ErrorType;
import com.ieltspath.content.domain.exception.AiDraftNotFoundException;
import com.ieltspath.content.domain.exception.DraftItemNotFoundException;
import com.ieltspath.content.domain.exception.InvalidContentStateException;
import com.ieltspath.content.domain.exception.InvalidDraftItemException;
import com.ieltspath.content.domain.repository.AiDraftRepository;
import com.ieltspath.content.domain.repository.ErrorTypeRepository;
import com.ieltspath.content.domain.vo.DraftKind;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.nio.charset.StandardCharsets;
import java.util.stream.Collectors;

/**
 * Lets the author change or drop one question of a draft that is still waiting for review. An edited question is
 * checked by the same rules as a generated one, including a stem the knowledge point or the draft already has. Items
 * are addressed by position, so after a removal the items behind it move up by one.
 */
@Service
@Transactional
public class EditDraftItemUseCase {

    private final AiDraftRepository drafts;
    private final ErrorTypeRepository errorTypes;
    private final QuestionStemReader stems;
    private final ObjectMapper json;
    private final SectionQuestionRules sourceRules;

    public EditDraftItemUseCase(AiDraftRepository drafts, ErrorTypeRepository errorTypes, QuestionStemReader stems,
                                ObjectMapper json, SectionQuestionRules sourceRules) {
        this.drafts = drafts;
        this.errorTypes = errorTypes;
        this.stems = stems;
        this.json = json;
        this.sourceRules = sourceRules;
    }

    public AiDraft edit(UUID author, UUID draftId, int index, QuestionDraftItemPatch patch) {
        AiDraft draft = readyDraft(author, draftId);
        ObjectNode result = result(draft);
        ArrayNode items = items(result);
        ensureMetadata(draft, result, items);
        item(items, index);
        return editAt(draft, result, items, index, patch);
    }

    public AiDraft remove(UUID author, UUID draftId, int index) {
        AiDraft draft = readyDraft(author, draftId);
        ObjectNode result = result(draft);
        ArrayNode items = items(result);
        ensureMetadata(draft, result, items);
        item(items, index);
        items.remove(index);
        result.put("revision", result.path("revision").asInt() + 1);
        draft.replaceResult(write(result));
        return drafts.save(draft);
    }

    public AiDraft edit(UUID author, UUID draftId, UUID itemId, int revision, QuestionDraftItemPatch patch) {
        AiDraft draft = readyDraft(author, draftId);
        ObjectNode result = result(draft);
        ArrayNode items = items(result);
        ensureMetadata(draft, result, items);
        requireRevision(result, revision);
        int index = indexOf(items, itemId);
        if (index < 0) throw new DraftItemNotFoundException(-1);
        AiDraft saved = editAt(draft, result, items, index, patch);
        return saved;
    }

    public AiDraft remove(UUID author, UUID draftId, UUID itemId, int revision) {
        AiDraft draft = readyDraft(author, draftId);
        ObjectNode result = result(draft);
        ArrayNode items = items(result);
        ensureMetadata(draft, result, items);
        requireRevision(result, revision);
        int index = indexOf(items, itemId);
        if (index < 0) throw new DraftItemNotFoundException(-1);
        items.remove(index);
        result.put("revision", revision + 1);
        draft.replaceResult(write(result));
        return drafts.save(draft);
    }

    private AiDraft editAt(AiDraft draft, ObjectNode result, ArrayNode items, int index,
                           QuestionDraftItemPatch patch) {
        JsonNode current = items.get(index);
        QuestionDraftRequest request = request(draft);
        ObjectNode candidate = QuestionDraftItems.toCandidate(current);
        apply(candidate, patch);
        String reason = request.questionType() == QuestionType.ESSAY ? reasonOfShortWriting(request, candidate, items, index)
                : request.source() != null ? reasonFromSource(request, candidate, items, index)
                : reasonFromKnowledgePoint(request, candidate, items, index);
        if (reason != null) throw new InvalidDraftItemException(reason);
        ObjectNode replacement = QuestionDraftItems.toItem(candidate, request.questionType(), request.difficulty());
        replacement.put("itemId", current.path("itemId").asText());
        items.set(index, replacement);
        result.put("revision", result.path("revision").asInt() + 1);
        draft.replaceResult(write(result));
        return drafts.save(draft);
    }

    /** A question of the knowledge point alone: its shape, then whether the point or the draft already asks it. */
    private String reasonFromKnowledgePoint(QuestionDraftRequest request, ObjectNode candidate, ArrayNode items, int index) {
        String reason = QuestionDraftValidator.rejectionReason(candidate, request.questionType(), approvedCodes(), Set.of());
        if (reason != null) return reason;
        List<KnownQuestion> others = bankOf(request);
        others.addAll(otherItems(items, index));
        return QuestionDuplicates.inLesson(KnownQuestion.ofCandidate(candidate), others, request.questionType())
                ? "DUPLICATE_STEM" : null;
    }

    private List<KnownQuestion> bankOf(QuestionDraftRequest request) {
        return QuestionDuplicates.known(stems.questionsOf(List.of(request.knowledgePointId())));
    }

    private static List<KnownQuestion> otherItems(ArrayNode items, int index) {
        List<KnownQuestion> others = new ArrayList<>();
        for (int other = 0; other < items.size(); other++) {
            if (other != index) others.add(KnownQuestion.ofCandidate(QuestionDraftItems.toCandidate(items.get(other))));
        }
        return others;
    }

    /** An author may keep any number of checklist items, at least one. */
    private String reasonOfShortWriting(QuestionDraftRequest request, ObjectNode candidate, ArrayNode items, int index) {
        List<String> others = otherStems(ShortWritingDrafts.existingStems(stems, request), items, index);
        String reason = ShortWritingDrafts.rejectionReason(candidate, request, Set.of(), 1, Integer.MAX_VALUE);
        return reason != null ? reason : duplicateReason(candidate, others);
    }

    /** The stems of the bank and of the other items of the draft. */
    private List<String> otherStems(List<String> bank, ArrayNode items, int index) {
        List<String> others = new ArrayList<>(bank);
        for (int other = 0; other < items.size(); other++) if (other != index) others.add(items.get(other).path("stem").asText());
        return others;
    }

    private static String duplicateReason(ObjectNode candidate, List<String> others) {
        return QuestionSimilarity.nearDuplicate(candidate.path("stem").asText(), others) ? "DUPLICATE_STEM" : null;
    }

    private Set<String> approvedCodes() {
        return errorTypes.findApprovedActive().stream().map(ErrorType::getCode).collect(Collectors.toSet());
    }

    /** A question written from a source is held to the rules of a question of a section, against the text it was written from. */
    private String reasonFromSource(QuestionDraftRequest request, ObjectNode candidate, ArrayNode items, int index) {
        String reason = SectionQuestionChecks.reason(candidate, request.questionType(), request.source().text(),
                bankOf(request), otherItems(items, index), sourceRules.duplicateThreshold(), sourceRules.sameAnswerThreshold(), sourceRules.maxAnswerWords(),
                sourceRules.maxCopiedWords(), sourceRules.maxStemChars());
        if (reason == null) return QuestionDraftValidator.hasUnknownCode(candidate, approvedCodes()) ? "UNKNOWN_ERROR_CODE" : null;
        return reason.contains(":") ? reason.substring(0, reason.indexOf(':')) : reason;
    }

    private void ensureMetadata(AiDraft draft, ObjectNode result, ArrayNode items) {
        boolean changed = !result.path("revision").canConvertToInt();
        if (changed) result.put("revision", 0);
        for (int index = 0; index < items.size(); index++) {
            JsonNode item = items.get(index);
            if (item.isObject() && !item.path("itemId").isTextual()) {
                ((ObjectNode) item).put("itemId", UUID.nameUUIDFromBytes((draft.getId() + ":" + index)
                        .getBytes(StandardCharsets.UTF_8)).toString());
                changed = true;
            }
        }
        if (changed) { draft.replaceResult(write(result)); drafts.save(draft); }
    }

    private int indexOf(ArrayNode items, UUID itemId) {
        for (int index = 0; index < items.size(); index++) if (itemId.toString().equals(items.get(index).path("itemId").asText())) return index;
        return -1;
    }

    private void requireRevision(ObjectNode result, int revision) {
        int current = result.path("revision").asInt(0);
        if (revision != current) throw new SectionDraftException(Kind.CONFLICT, "DRAFT_CHANGED",
                "Bản nháp đã được thay đổi. Tải lại rồi thử lại.", java.util.Map.of());
    }

    private static void apply(ObjectNode candidate, QuestionDraftItemPatch patch) {
        if (patch.stem() != null) candidate.put("stem", patch.stem());
        if (patch.explanation() != null) candidate.put("explanation", patch.explanation());
        if (patch.options() != null) {
            ArrayNode options = candidate.putArray("options");
            patch.options().forEach(option -> options.addObject().put("optionKey", option.optionKey())
                    .put("content", option.content()));
        }
        if (patch.correct() != null) candidate.put("correct", patch.correct());
        if (patch.distractors() != null) {
            ObjectNode distractors = candidate.putObject("distractors");
            patch.distractors().forEach(distractors::put);
        }
        if (patch.accepted() != null) {
            ArrayNode accepted = candidate.putArray("accepted");
            patch.accepted().forEach(accepted::add);
        }
        if (patch.hint() != null) candidate.put("hint", patch.hint());
        if (patch.format() != null) candidate.put("format", patch.format());
        if (patch.minWords() != null) candidate.put("minWords", patch.minWords());
        if (patch.maxWords() != null) candidate.put("maxWords", patch.maxWords());
        if (patch.chartFacts() != null) candidate.put("chartFacts", patch.chartFacts());
        if (patch.checklist() != null) {
            ArrayNode checklist = candidate.putArray("checklist");
            patch.checklist().forEach(item -> {
                ObjectNode entry = checklist.addObject().put("code", item.code() == null ? "" : item.code())
                        .put("knowledgePointCode", item.knowledgePointCode()).put("criterion", item.criterion());
                if (item.required() != null) entry.put("required", item.required().booleanValue());
            });
        }
    }

    private AiDraft readyDraft(UUID author, UUID draftId) {
        AiDraft draft = drafts.findByIdForUpdate(draftId)
                .filter(found -> found.getRequestedBy().equals(author))
                .orElseThrow(() -> new AiDraftNotFoundException(draftId));
        if (draft.getKind() != DraftKind.QUESTIONS) {
            throw new InvalidContentStateException("Bản nháp này không phải bản nháp câu hỏi");
        }
        return draft;
    }

    private ObjectNode result(AiDraft draft) {
        try {
            JsonNode parsed = draft.getResultJson() == null ? null : json.readTree(draft.getResultJson());
            if (parsed instanceof ObjectNode object) return object;
        } catch (JsonProcessingException invalid) {
            // falls through to the same refusal as a result that is not an object
        }
        throw new InvalidContentStateException("Không đọc được kết quả bản nháp đã lưu");
    }

    private ArrayNode items(ObjectNode result) {
        if (result.path("items") instanceof ArrayNode items) return items;
        throw new InvalidContentStateException("Kết quả bản nháp đã lưu không có câu hỏi nào");
    }

    private JsonNode item(ArrayNode items, int index) {
        if (index < 0 || index >= items.size()) {
            throw new DraftItemNotFoundException(index);
        }
        return items.get(index);
    }

    private QuestionDraftRequest request(AiDraft draft) {
        try {
            return json.readValue(draft.getRequestJson(), QuestionDraftRequest.class);
        } catch (JsonProcessingException invalid) {
            throw new InvalidContentStateException("Không đọc được yêu cầu bản nháp đã lưu");
        }
    }

    private String write(JsonNode node) {
        try {
            return json.writeValueAsString(node);
        } catch (JsonProcessingException invalid) {
            throw new IllegalStateException("Không ghi được kết quả bản nháp", invalid);
        }
    }
}
