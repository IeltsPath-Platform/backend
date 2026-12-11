package com.ieltspath.content.application.usecase;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.ieltspath.content.application.command.QuestionDraftRequest;
import com.ieltspath.content.application.port.LessonSourceStore;
import com.ieltspath.content.application.service.SourceText;
import com.ieltspath.content.domain.aggregate.AiDraft;
import com.ieltspath.content.domain.exception.AiDraftNotFoundException;
import com.ieltspath.content.domain.repository.AiDraftRepository;
import com.ieltspath.content.domain.repository.LessonAuthoringRepository;
import com.ieltspath.content.domain.vo.DraftKind;
import com.ieltspath.content.domain.vo.DraftStatus;
import com.ieltspath.content.domain.vo.LessonAuthoringSnapshot;
import com.ieltspath.content.domain.vo.LessonStatus;
import com.ieltspath.content.domain.vo.QuestionDifficulty;
import com.ieltspath.content.domain.vo.QuestionType;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class LessonQuestionDraftDetailUseCaseTest {
    private static final String TEXT = "The garden opens at nine every morning.";

    private final ObjectMapper json = new ObjectMapper();
    private final UUID author = UUID.randomUUID();
    private final UUID lessonId = UUID.randomUUID();
    private final UUID assetId = UUID.randomUUID();
    private final AiDraftRepository drafts = mock(AiDraftRepository.class);
    private final LessonAuthoringRepository lessons = mock(LessonAuthoringRepository.class);
    private final LessonSourceStore sources = mock(LessonSourceStore.class);
    private final LessonQuestionDraftDetailUseCase useCase = new LessonQuestionDraftDetailUseCase(drafts, lessons, sources, json);

    private AiDraft draft(UUID owner, QuestionDraftRequest.Source source) throws Exception {
        String request = json.writeValueAsString(new QuestionDraftRequest(UUID.randomUUID(), QuestionType.FILL_IN_BLANK, 1,
                QuestionDifficulty.MEDIUM, null, lessonId, null, source == null ? null : assetId, source));
        AiDraft draft = new AiDraft(UUID.randomUUID(), DraftKind.QUESTIONS, DraftStatus.READY, owner, request, "{\"items\":[]}",
                null, null, null, Instant.now(), null, Instant.now(), null, null, null);
        when(drafts.findById(draft.getId())).thenReturn(Optional.of(draft));
        return draft;
    }

    private void lesson(LessonStatus status) {
        when(lessons.findSnapshotById(lessonId)).thenReturn(Optional.of(new LessonAuthoringSnapshot(lessonId,
                UUID.randomUUID(), "L-1", "Lesson", null, null, 10, 0, status, Instant.now(), Instant.now(), List.of(), List.of())));
    }

    private void holdsText(String text) {
        when(sources.find(lessonId, assetId)).thenReturn(Optional.of(new LessonSourceStore.Source(assetId, UUID.randomUUID(), 1, "PASSAGE", text, List.of())));
    }

    private QuestionDraftRequest.Source source() {
        return new QuestionDraftRequest.Source("PASSAGE", TEXT, SourceText.sha256(TEXT));
    }

    @Test
    void aDraftOfALessonThatStillHoldsItsSourceIsOk() throws Exception {
        lesson(LessonStatus.DRAFT);
        holdsText("  " + TEXT + "\r\n");
        AiDraft draft = draft(author, source());

        var detail = useCase.execute(author, draft.getId());

        assertThat(detail.state()).isEqualTo("OK");
        assertThat(detail.sourceChanged()).isFalse();
    }

    @Test
    void aDraftWhoseSourceWasRemovedOrChangedCanOnlyBeRejected() throws Exception {
        lesson(LessonStatus.DRAFT);
        AiDraft draft = draft(author, source());
        when(sources.find(lessonId, assetId)).thenReturn(Optional.empty());
        assertThat(useCase.execute(author, draft.getId()).state()).isEqualTo("MISSING");

        holdsText(TEXT + " And it closes at five.");
        assertThat(useCase.execute(author, draft.getId()).state()).isEqualTo("MISSING");
    }

    @Test
    void aDraftOfAPublishedOrMissingLessonIsReportedAsSuch() throws Exception {
        AiDraft draft = draft(author, null);
        lesson(LessonStatus.PUBLISHED);
        assertThat(useCase.execute(author, draft.getId()).state()).isEqualTo("VERSION_NOT_DRAFT");

        when(lessons.findSnapshotById(lessonId)).thenReturn(Optional.empty());
        assertThat(useCase.execute(author, draft.getId()).state()).isEqualTo("MISSING");
    }

    @Test
    void anotherAuthorsDraftDoesNotExistForTheCaller() throws Exception {
        AiDraft draft = draft(UUID.randomUUID(), null);

        assertThatThrownBy(() -> useCase.execute(author, draft.getId())).isInstanceOf(AiDraftNotFoundException.class);
    }
}
