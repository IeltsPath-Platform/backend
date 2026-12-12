package com.ieltspath.content.application.usecase;

import com.ieltspath.content.application.exception.SectionDraftException.Kind;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.ieltspath.content.application.command.QuestionDraftRequest;
import com.ieltspath.content.application.port.LessonSourceStore;
import com.ieltspath.content.application.port.QuestionDraftLimits;
import com.ieltspath.content.application.result.LessonSourceRules;
import com.ieltspath.content.application.service.QuestionDraftValidator;
import com.ieltspath.content.application.service.ShortWritingDrafts;
import com.ieltspath.content.domain.vo.Skill;
import com.ieltspath.content.application.service.QuestionSourcePolicy;
import com.ieltspath.content.application.service.SourceText;
import com.ieltspath.content.domain.aggregate.AiDraft;
import com.ieltspath.content.domain.aggregate.KnowledgePoint;
import com.ieltspath.content.domain.exception.InvalidContentStateException;
import com.ieltspath.content.domain.exception.KnowledgePointNotFoundException;
import com.ieltspath.content.domain.repository.KnowledgePointRepository;
import com.ieltspath.content.domain.repository.LessonAuthoringRepository;
import com.ieltspath.content.domain.repository.AiDraftRepository;
import com.ieltspath.content.application.exception.SectionDraftException;
import com.ieltspath.content.domain.vo.BlockType;
import com.ieltspath.content.domain.vo.LessonStatus;
import com.ieltspath.content.domain.vo.ContentStatus;
import com.ieltspath.content.domain.vo.DraftKind;
import com.ieltspath.content.domain.vo.QuestionType;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.beans.factory.annotation.Autowired;

import java.util.Map;
import java.util.UUID;
import java.util.Objects;
import java.util.List;
import java.util.Comparator;
import java.util.Collection;

/** Validates an author's request for question drafts, then queues it against the author's allowance. */
@Service
@Transactional
public class RequestQuestionDraftUseCase {

    static final int MAX_INSTRUCTIONS = 500;

    private final KnowledgePointRepository knowledgePoints;
    private final StartAiDraftUseCase start;
    private final ObjectMapper json;
    private final QuestionDraftLimits limits;
    private final LessonAuthoringRepository lessons;
    private final AiDraftRepository drafts;
    private final LessonSourceStore sources;
    private final LessonSourceRules sourceRules;

    @Autowired
    public RequestQuestionDraftUseCase(KnowledgePointRepository knowledgePoints, StartAiDraftUseCase start,
                                       ObjectMapper json, QuestionDraftLimits limits,
                                       LessonAuthoringRepository lessons, AiDraftRepository drafts,
                                       LessonSourceStore sources, LessonSourceRules sourceRules) {
        this.knowledgePoints = knowledgePoints;
        this.start = start;
        this.json = json;
        this.limits = limits;
        this.lessons = lessons;
        this.drafts = drafts;
        this.sources = sources;
        this.sourceRules = sourceRules;
    }

    public RequestQuestionDraftUseCase(KnowledgePointRepository knowledgePoints, StartAiDraftUseCase start,
                                       ObjectMapper json, QuestionDraftLimits limits) {
        this(knowledgePoints, start, json, limits, null, null, null, null);
    }

    public AiDraft findOpen(UUID author, UUID lessonId) {
        return drafts.findOpenLessonQuestionDraft(author, lessonId)
                .orElseThrow(() -> new IllegalArgumentException("Bài học chưa có bản nháp đang mở."));
    }

    public AiDraft execute(UUID author, QuestionDraftRequest request) {
        KnowledgePoint point = knowledgePoints.findById(request.knowledgePointId())
                .orElseThrow(() -> new KnowledgePointNotFoundException(request.knowledgePointId()));
        if (point.getStatus() != ContentStatus.ACTIVE) {
            throw new InvalidContentStateException("Điểm kiến thức đang ngừng dùng");
        }
        boolean writing = request.questionType() == QuestionType.ESSAY;
        if (request.questionType() == null || (!writing && !QuestionDraftValidator.supports(request.questionType()))) {
            throw new IllegalArgumentException("AI chưa viết được loại câu hỏi này");
        }
        QuestionDraftRequest.Source source = null;
        QuestionDraftRequest.ShortWriting shortWriting = null;
        Skill lessonSkill = null;
        if (writing && request.lessonId() == null) {
            throw new IllegalArgumentException("Đề viết ngắn chỉ sinh được trong một bài học.");
        }
        if (request.lessonId() != null) {
            if (lessons == null) throw new IllegalArgumentException("Không thể sinh câu hỏi cho bài học.");
            var lesson = lessons.lockAndFindById(request.lessonId())
                    .orElseThrow(() -> new IllegalArgumentException("Không tìm thấy bài học."));
            if (lesson.getStatus() != LessonStatus.DRAFT) throw new IllegalArgumentException("Bài học không còn là bản nháp.");
            if (!lesson.getKnowledgePointIds().contains(point.getId())) throw new IllegalArgumentException("Điểm kiến thức không thuộc bài học.");
            if (request.blockId() != null) {
                var block = lesson.requireBlock(request.blockId());
                if (block.getType() != BlockType.EXERCISE) throw new IllegalArgumentException("Khối đích không phải khối bài tập.");
            }
            var open = drafts.findOpenLessonQuestionDraft(author, request.lessonId());
            if (open.isPresent()) throw new SectionDraftException(Kind.CONFLICT, "LESSON_DRAFT_OPEN",
                    "Bài học đã có một lượt sinh câu hỏi đang mở.", Map.of("draftId", open.get().getId()));
            source = sourceOf(point, request);
            lessonSkill = lessons.courseTopicSkillForLesson(lesson.getId()).orElse(null);
            if (writing) shortWriting = shortWriting(point, request, lesson.getKnowledgePointIds());
        } else if (request.blockId() != null) {
            throw new IllegalArgumentException("Cần chọn bài học cho khối bài tập.");
        }
        int maxItems = writing ? ShortWritingDrafts.MAX_COUNT
                : source == null ? limits.maxItemsPerRequest() : sourceRules.maxCount();
        if (request.count() < 1 || request.count() > maxItems) {
            throw new IllegalArgumentException("Số câu phải từ 1 đến " + maxItems);
        }
        if (source != null && SourceText.words(source.text()) < sourceRules.shortWords()
                && request.count() > sourceRules.shortMaxCount()) {
            throw new IllegalArgumentException("Nguồn dưới " + sourceRules.shortWords() + " từ chỉ đủ cho tối đa "
                    + sourceRules.shortMaxCount() + " câu.");
        }
        if (request.instructions() != null && request.instructions().length() > MAX_INSTRUCTIONS) {
            throw new IllegalArgumentException("Hướng dẫn thêm không được dài quá " + MAX_INSTRUCTIONS + " ký tự");
        }
        QuestionDraftRequest normalized = new QuestionDraftRequest(request.knowledgePointId(), request.questionType(),
                request.count(), com.ieltspath.content.domain.vo.QuestionDifficulty.MEDIUM, request.instructions(),
                request.lessonId(), request.blockId(), source == null ? null : request.sourceAssetId(), source,
                shortWriting, lessonSkill);
        return start.execute(author, DraftKind.QUESTIONS, body(normalized), limits.dailyLimit());
    }

    /** The settings the author chose, with the active points of the lesson a checklist item may prove. */
    private QuestionDraftRequest.ShortWriting shortWriting(KnowledgePoint point, QuestionDraftRequest request,
                                                           Collection<UUID> lessonPointIds) {
        if (!ShortWritingDrafts.allowedFor(point)) {
            throw new IllegalArgumentException("Chỉ điểm kiến thức kỹ năng Viết (không phải ngữ pháp, từ vựng) mới sinh được đề viết ngắn.");
        }
        var chosen = request.shortWriting();
        if (chosen == null || !ShortWritingDrafts.FORMATS.contains(Objects.toString(chosen.format(), ""))) {
            throw new IllegalArgumentException("Cần chọn dạng bài viết ngắn.");
        }
        if (chosen.minWords() == null || chosen.maxWords() == null || chosen.minWords() < 1
                || chosen.maxWords() < chosen.minWords()) {
            throw new IllegalArgumentException("Số từ tối thiểu phải từ 1 và không lớn hơn số từ tối đa.");
        }
        List<QuestionDraftRequest.ShortWriting.Point> allowed = knowledgePoints.findByIds(lessonPointIds).stream()
                .filter(known -> known.getStatus() == ContentStatus.ACTIVE)
                .sorted(Comparator.comparing(KnowledgePoint::getCode))
                .map(known -> new QuestionDraftRequest.ShortWriting.Point(known.getId(), known.getCode(), known.getName()))
                .toList();
        return new QuestionDraftRequest.ShortWriting(chosen.format(), chosen.minWords(), chosen.maxWords(), allowed);
    }

    /**
     * A Reading or Listening strategy point is practised on a text, so its questions are written from a passage or a
     * transcript of the lesson. Other points need none. A true/false/not-given question needs a passage to be judged on.
     */
    private QuestionDraftRequest.Source sourceOf(KnowledgePoint point, QuestionDraftRequest request) {
        String wanted = QuestionSourcePolicy.sourceType(point);
        boolean reading = QuestionSourcePolicy.PASSAGE.equals(wanted);
        if (request.questionType() == QuestionType.TRUE_FALSE_NOT_GIVEN && !reading) {
            throw new IllegalArgumentException("Dạng Đúng/Sai/Không có thông tin cần một bài đọc làm nguồn.");
        }
        if (wanted == null) return null;
        if (request.sourceAssetId() == null) {
            throw new SectionDraftException(Kind.REJECTED, "LESSON_SOURCE_REQUIRED",
                    reading ? "Cần chọn bài đọc của bài học để sinh câu hỏi."
                            : "Cần chọn đoạn nghe có transcript của bài học để sinh câu hỏi.", Map.of());
        }
        var found = sources.find(request.lessonId(), request.sourceAssetId()).filter(candidate -> wanted.equals(candidate.type()));
        if (found.isEmpty()) {
            throw new SectionDraftException(Kind.REJECTED, "LESSON_SOURCE_REQUIRED",
                    "Nguồn đã chọn không thuộc bài học hoặc không phù hợp với kỹ năng của điểm kiến thức.", Map.of());
        }
        String text = SourceText.normalize(found.get().text());
        if (text.length() > sourceRules.maxChars()) {
            throw new SectionDraftException(Kind.REJECTED, "LESSON_SOURCE_TOO_LONG",
                    "Nội dung nguồn vượt quá giới hạn " + sourceRules.maxChars() + " ký tự.", Map.of());
        }
        if (SourceText.words(text) < sourceRules.minWords()) {
            throw new SectionDraftException(Kind.REJECTED, "LESSON_SOURCE_TOO_SHORT",
                    "Nội dung nguồn phải có ít nhất " + sourceRules.minWords() + " từ.", Map.of());
        }
        return new QuestionDraftRequest.Source(wanted, text, SourceText.sha256(text));
    }

    private String body(QuestionDraftRequest request) {
        try {
            return json.writeValueAsString(request);
        } catch (JsonProcessingException invalid) {
            throw new IllegalStateException("Không ghi được yêu cầu", invalid);
        }
    }
}
