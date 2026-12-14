package com.ieltspath.content.application.usecase;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.ieltspath.content.application.command.QuestionDraftRequest;
import com.ieltspath.content.application.port.LessonSourceStore;
import com.ieltspath.content.application.service.SourceText;
import com.ieltspath.content.domain.aggregate.AiDraft;
import com.ieltspath.content.domain.exception.AiDraftNotFoundException;
import com.ieltspath.content.domain.exception.InvalidContentStateException;
import com.ieltspath.content.domain.repository.AiDraftRepository;
import com.ieltspath.content.domain.repository.LessonAuthoringRepository;
import com.ieltspath.content.domain.vo.DraftKind;
import com.ieltspath.content.domain.vo.LessonStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

/**
 * A question draft with what the review needs to know about the place it is going to. The state uses the words of a
 * section draft: OK, MISSING (the lesson or the source is gone, or the source was changed) and VERSION_NOT_DRAFT (the
 * lesson was published). Only OK lets the author add questions.
 */
@Service
public class LessonQuestionDraftDetailUseCase {

    public record Detail(AiDraft draft, boolean sourceChanged, String state) {
    }

    private final AiDraftRepository drafts;
    private final LessonAuthoringRepository lessons;
    private final LessonSourceStore sources;
    private final ObjectMapper json;

    public LessonQuestionDraftDetailUseCase(AiDraftRepository drafts, LessonAuthoringRepository lessons,
                                            LessonSourceStore sources, ObjectMapper json) {
        this.drafts = drafts;
        this.lessons = lessons;
        this.sources = sources;
        this.json = json;
    }

    @Transactional(readOnly = true)
    public Detail execute(UUID author, UUID draftId) {
        AiDraft draft = drafts.findById(draftId)
                .filter(found -> found.getRequestedBy().equals(author) && found.getKind() == DraftKind.QUESTIONS)
                .orElseThrow(() -> new AiDraftNotFoundException(draftId));
        QuestionDraftRequest request = read(draft);
        return new Detail(draft, false, request.lessonId() == null ? "OK" : lessonState(request));
    }

    private String lessonState(QuestionDraftRequest request) {
        var lesson = lessons.findSnapshotById(request.lessonId());
        if (lesson.isEmpty()) return "MISSING";
        if (lesson.get().status() != LessonStatus.DRAFT) return "VERSION_NOT_DRAFT";
        if (request.source() == null) return "OK";
        boolean sameSource = sources.find(request.lessonId(), request.sourceAssetId())
                .filter(found -> SourceText.sha256(SourceText.normalize(found.text())).equals(request.source().sha256()))
                .isPresent();
        return sameSource ? "OK" : "MISSING";
    }

    private QuestionDraftRequest read(AiDraft draft) {
        try {
            return json.readValue(draft.getRequestJson(), QuestionDraftRequest.class);
        } catch (JsonProcessingException invalid) {
            throw new InvalidContentStateException("Không đọc được yêu cầu bản nháp đã lưu");
        }
    }
}
