package com.ieltspath.content.application.usecase;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.ieltspath.content.application.command.QuestionDraftRequest;
import com.ieltspath.content.application.exception.SectionDraftException;
import com.ieltspath.content.application.port.LessonSourceStore;
import com.ieltspath.content.application.port.QuestionDraftLimits;
import com.ieltspath.content.application.result.LessonSourceRules;
import com.ieltspath.content.domain.aggregate.KnowledgePoint;
import com.ieltspath.content.domain.aggregate.Lesson;
import com.ieltspath.content.domain.repository.AiDraftRepository;
import com.ieltspath.content.domain.repository.KnowledgePointRepository;
import com.ieltspath.content.domain.repository.LessonAuthoringRepository;
import com.ieltspath.content.domain.vo.ContentStatus;
import com.ieltspath.content.domain.vo.DraftKind;
import com.ieltspath.content.domain.vo.KnowledgePointKind;
import com.ieltspath.content.domain.vo.LessonStatus;
import com.ieltspath.content.domain.vo.QuestionDifficulty;
import com.ieltspath.content.domain.vo.QuestionType;
import com.ieltspath.content.domain.vo.Skill;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/** A request for a lesson: which knowledge points are written from a passage or transcript, and what refuses a request. */
class RequestLessonSourceQuestionDraftUseCaseTest {
    private final ObjectMapper json = new ObjectMapper();
    private final UUID author = UUID.randomUUID();
    private final UUID lessonId = UUID.randomUUID();
    private final UUID pointId = UUID.randomUUID();
    private final UUID assetId = UUID.randomUUID();
    private final KnowledgePointRepository points = mock(KnowledgePointRepository.class);
    private final StartAiDraftUseCase start = mock(StartAiDraftUseCase.class);
    private final LessonAuthoringRepository lessons = mock(LessonAuthoringRepository.class);
    private final AiDraftRepository drafts = mock(AiDraftRepository.class);
    private final LessonSourceStore sources = mock(LessonSourceStore.class);
    private final QuestionDraftLimits limits = new QuestionDraftLimits() {
        @Override public int maxItemsPerRequest() { return 20; }
        @Override public int dailyLimit() { return 20; }
    };
    private final RequestQuestionDraftUseCase useCase = new RequestQuestionDraftUseCase(points, start, json, limits,
            lessons, drafts, sources, new LessonSourceRules(40, 80, 3, 10, 20_000));

    private static String words(int count) {
        return "word ".repeat(count).strip();
    }

    private void point(Skill skill, KnowledgePointKind kind) {
        KnowledgePoint point = mock(KnowledgePoint.class);
        when(point.getId()).thenReturn(pointId);
        when(point.getStatus()).thenReturn(ContentStatus.ACTIVE);
        when(point.getSkill()).thenReturn(skill);
        when(point.getKind()).thenReturn(kind);
        when(points.findById(pointId)).thenReturn(Optional.of(point));
        when(lessons.lockAndFindById(lessonId)).thenReturn(Optional.of(new Lesson(lessonId, UUID.randomUUID(), "L-1",
                "Lesson", null, null, 10, 0, LessonStatus.DRAFT, Instant.now(), List.of(), List.of(pointId))));
        when(drafts.findOpenLessonQuestionDraft(author, lessonId)).thenReturn(Optional.empty());
    }

    private void source(String type, String text) {
        when(sources.find(lessonId, assetId)).thenReturn(Optional.of(
                new LessonSourceStore.Source(assetId, UUID.randomUUID(), 2, type, text, List.of())));
    }

    private QuestionDraftRequest request(QuestionType type, int count, UUID sourceAssetId) {
        return new QuestionDraftRequest(pointId, type, count, QuestionDifficulty.MEDIUM, null, lessonId, null, sourceAssetId, null);
    }

    private JsonNode stored() throws Exception {
        ArgumentCaptor<String> body = ArgumentCaptor.forClass(String.class);
        verify(start).execute(eq(author), eq(DraftKind.QUESTIONS), body.capture(), anyInt());
        return json.readTree(body.getValue());
    }

    @Test
    void aReadingPointNeedsAPassageAndTheServerKeepsItsText() throws Exception {
        point(Skill.READING, KnowledgePointKind.STRATEGY);
        source("PASSAGE", "\n  " + words(60) + "  \n");

        useCase.execute(author, request(QuestionType.MULTIPLE_CHOICE, 3, assetId));

        JsonNode request = stored();
        assertThat(request.path("sourceAssetId").asText()).isEqualTo(assetId.toString());
        assertThat(request.path("source").path("type").asText()).isEqualTo("PASSAGE");
        assertThat(request.path("source").path("text").asText()).isEqualTo(words(60));
        assertThat(request.path("source").path("sha256").asText()).hasSize(64);
    }

    @Test
    void aListeningPointNeedsATranscript() throws Exception {
        point(Skill.LISTENING, KnowledgePointKind.STRATEGY);
        source("TRANSCRIPT", words(90));

        useCase.execute(author, request(QuestionType.FILL_IN_BLANK, 10, assetId));

        assertThat(stored().path("source").path("type").asText()).isEqualTo("TRANSCRIPT");
    }

    @Test
    void aRequestWithoutAnySourceIsRefusedAndTakesNoUse() {
        point(Skill.READING, KnowledgePointKind.STRATEGY);

        assertThatThrownBy(() -> useCase.execute(author, request(QuestionType.MULTIPLE_CHOICE, 3, null)))
                .isInstanceOfSatisfying(SectionDraftException.class, failure -> {
                    assertThat(failure.kind()).isEqualTo(SectionDraftException.Kind.REJECTED);
                    assertThat(failure.code()).isEqualTo("LESSON_SOURCE_REQUIRED");
                });
        verifyNoInteractions(start);
    }

    @Test
    void aSourceOfAnotherLessonOrAnotherKindIsRefused() {
        point(Skill.READING, KnowledgePointKind.STRATEGY);
        when(sources.find(lessonId, assetId)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> useCase.execute(author, request(QuestionType.MULTIPLE_CHOICE, 3, assetId)))
                .isInstanceOfSatisfying(SectionDraftException.class, failure -> assertThat(failure.code()).isEqualTo("LESSON_SOURCE_REQUIRED"));

        source("TRANSCRIPT", words(90));
        assertThatThrownBy(() -> useCase.execute(author, request(QuestionType.MULTIPLE_CHOICE, 3, assetId)))
                .isInstanceOfSatisfying(SectionDraftException.class, failure -> assertThat(failure.code()).isEqualTo("LESSON_SOURCE_REQUIRED"));
        verifyNoInteractions(start);
    }

    @Test
    void aSourceTooShortOrTooLongIsRefusedAndTakesNoUse() {
        point(Skill.READING, KnowledgePointKind.STRATEGY);
        source("PASSAGE", words(39));
        assertThatThrownBy(() -> useCase.execute(author, request(QuestionType.MULTIPLE_CHOICE, 1, assetId)))
                .isInstanceOfSatisfying(SectionDraftException.class, failure -> assertThat(failure.code()).isEqualTo("LESSON_SOURCE_TOO_SHORT"));

        source("PASSAGE", "x".repeat(20_001));
        assertThatThrownBy(() -> useCase.execute(author, request(QuestionType.MULTIPLE_CHOICE, 1, assetId)))
                .isInstanceOfSatisfying(SectionDraftException.class, failure -> assertThat(failure.code()).isEqualTo("LESSON_SOURCE_TOO_LONG"));
        verifyNoInteractions(start);
    }

    @Test
    void aShortSourceAllowsOnlyFewQuestions() throws Exception {
        point(Skill.READING, KnowledgePointKind.STRATEGY);
        source("PASSAGE", words(79));

        assertThatThrownBy(() -> useCase.execute(author, request(QuestionType.MULTIPLE_CHOICE, 4, assetId)))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("3");
        verify(start, never()).execute(any(), any(), anyString(), anyInt());

        useCase.execute(author, request(QuestionType.MULTIPLE_CHOICE, 3, assetId));
        assertThat(stored().path("count").asInt()).isEqualTo(3);
    }

    @Test
    void aSourceOfEightyWordsAllowsTenQuestionsButNotMore() {
        point(Skill.READING, KnowledgePointKind.STRATEGY);
        source("PASSAGE", words(80));

        useCase.execute(author, request(QuestionType.MULTIPLE_CHOICE, 10, assetId));
        assertThatThrownBy(() -> useCase.execute(author, request(QuestionType.MULTIPLE_CHOICE, 11, assetId)))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("10");
    }

    @Test
    void trueFalseNotGivenNeedsAPassageToBeJudgedOn() {
        point(Skill.LISTENING, KnowledgePointKind.STRATEGY);
        source("TRANSCRIPT", words(90));
        assertThatThrownBy(() -> useCase.execute(author, request(QuestionType.TRUE_FALSE_NOT_GIVEN, 3, assetId)))
                .isInstanceOf(IllegalArgumentException.class);

        point(Skill.WRITING, KnowledgePointKind.GRAMMAR);
        assertThatThrownBy(() -> useCase.execute(author, request(QuestionType.TRUE_FALSE_NOT_GIVEN, 3, null)))
                .isInstanceOf(IllegalArgumentException.class);
        verifyNoInteractions(start);
    }

    @Test
    void trueFalseNotGivenIsFineOnAReadingPassage() throws Exception {
        point(Skill.READING, KnowledgePointKind.STRATEGY);
        source("PASSAGE", words(90));

        useCase.execute(author, request(QuestionType.TRUE_FALSE_NOT_GIVEN, 3, assetId));

        assertThat(stored().path("questionType").asText()).isEqualTo("TRUE_FALSE_NOT_GIVEN");
    }

    @Test
    void aGrammarOrVocabularyPointIsWrittenAsBeforeEvenIfASourceIsSent() throws Exception {
        point(Skill.WRITING, KnowledgePointKind.GRAMMAR);

        useCase.execute(author, request(QuestionType.MULTIPLE_CHOICE, 15, assetId));

        JsonNode request = stored();
        assertThat(request.path("source").isNull()).isTrue();
        assertThat(request.path("sourceAssetId").isNull()).isTrue();
        verifyNoInteractions(sources);
    }
}
