package com.ieltspath.content.application.usecase;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.ieltspath.content.application.command.QuestionDraftRequest;
import com.ieltspath.content.application.exception.SectionDraftException;
import com.ieltspath.content.application.port.LessonSourceStore;
import com.ieltspath.content.application.port.QuestionStemReader;
import com.ieltspath.content.application.result.QuestionResult;
import com.ieltspath.content.application.service.SourceText;
import com.ieltspath.content.domain.aggregate.AiDraft;
import com.ieltspath.content.domain.aggregate.KnowledgePoint;
import com.ieltspath.content.domain.aggregate.Lesson;
import com.ieltspath.content.domain.aggregate.LessonBlock;
import com.ieltspath.content.domain.aggregate.Question;
import com.ieltspath.content.domain.entity.QuestionVersion;
import com.ieltspath.content.domain.repository.AiDraftRepository;
import com.ieltspath.content.domain.repository.KnowledgePointRepository;
import com.ieltspath.content.domain.repository.LessonAuthoringRepository;
import com.ieltspath.content.domain.repository.QuestionRepository;
import com.ieltspath.content.domain.vo.BlockType;
import com.ieltspath.content.domain.vo.ContentStatus;
import com.ieltspath.content.domain.vo.DraftKind;
import com.ieltspath.content.domain.vo.DraftStatus;
import com.ieltspath.content.domain.vo.LessonStatus;
import com.ieltspath.content.domain.vo.PublicationStatus;
import com.ieltspath.content.domain.vo.QuestionDifficulty;
import com.ieltspath.content.domain.vo.QuestionType;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** Approving questions written from a passage puts them right below it, and only while the lesson still holds that passage. */
class ApproveLessonSourceQuestionDraftUseCaseTest {
    private static final String TEXT = "The garden opens at nine every morning and closes at five in the evening.";

    private final ObjectMapper json = new ObjectMapper();
    private final UUID author = UUID.randomUUID();
    private final UUID lessonId = UUID.randomUUID();
    private final UUID pointId = UUID.randomUUID();
    private final UUID assetId = UUID.randomUUID();
    private final UUID itemId = UUID.randomUUID();
    private final UUID versionId = UUID.randomUUID();
    private final AiDraftRepository drafts = mock(AiDraftRepository.class);
    private final LessonAuthoringRepository lessons = mock(LessonAuthoringRepository.class);
    private final QuestionRepository questions = mock(QuestionRepository.class);
    private final QuestionStemReader stems = mock(QuestionStemReader.class);
    private final KnowledgePointRepository points = mock(KnowledgePointRepository.class);
    private final LessonSourceStore sources = mock(LessonSourceStore.class);
    private final CreateQuestionUseCase create = mock(CreateQuestionUseCase.class);
    private final AddQuestionVersionUseCase addVersion = mock(AddQuestionVersionUseCase.class);

    private LessonBlock intro;
    private LessonBlock passage;
    private LessonBlock exercise;
    private LessonBlock afterwards;

    @BeforeEach
    void setUp() {
        intro = block(BlockType.TEXT, 0);
        passage = block(BlockType.ASSET, 1);
        exercise = block(BlockType.EXERCISE, 2);
        afterwards = block(BlockType.TEXT, 3);
        KnowledgePoint point = mock(KnowledgePoint.class);
        when(point.getStatus()).thenReturn(ContentStatus.ACTIVE);
        when(points.findById(pointId)).thenReturn(Optional.of(point));
        when(stems.stemsOf(pointId)).thenReturn(List.of());
        when(lessons.courseTopicSkillForLesson(lessonId)).thenReturn(Optional.empty());
        when(sources.essayBlockIds(lessonId)).thenReturn(Set.of());
        when(sources.find(lessonId, assetId)).thenReturn(Optional.of(
                new LessonSourceStore.Source(assetId, passage.getId(), 1, "PASSAGE", TEXT, List.of())));
        UUID questionId = UUID.randomUUID();
        when(create.execute(any())).thenReturn(new QuestionResult(questionId, QuestionType.MULTIPLE_CHOICE, null, null,
                PublicationStatus.DRAFT, null, Instant.now(), Instant.now()));
        Question saved = mock(Question.class);
        QuestionVersion version = mock(QuestionVersion.class);
        when(version.getId()).thenReturn(versionId);
        when(saved.getVersions()).thenReturn(new ArrayList<>(List.of(version)));
        when(questions.findById(questionId)).thenReturn(Optional.of(saved));
    }

    private LessonBlock block(BlockType type, int sortOrder) {
        return switch (type) {
            case TEXT -> LessonBlock.create(lessonId, type, sortOrder, "text", null, List.of(), List.of(), List.of());
            case ASSET -> LessonBlock.create(lessonId, type, sortOrder, null, assetId, List.of(), List.of(), List.of());
            default -> LessonBlock.create(lessonId, type, sortOrder, null, null, List.of(), List.of(UUID.randomUUID()), List.of());
        };
    }

    private Lesson lesson(LessonBlock... blocks) {
        Lesson lesson = new Lesson(lessonId, UUID.randomUUID(), "L-1", "Lesson", null, null, 10, 0, LessonStatus.DRAFT,
                Instant.now(), List.of(blocks), List.of(pointId));
        when(lessons.lockAndFindById(lessonId)).thenReturn(Optional.of(lesson));
        when(lessons.save(lesson)).thenReturn(lesson);
        return lesson;
    }

    private AiDraft draft(String sourceText) throws Exception {
        var source = new QuestionDraftRequest.Source("PASSAGE", sourceText, SourceText.sha256(sourceText));
        String request = json.writeValueAsString(new QuestionDraftRequest(pointId, QuestionType.MULTIPLE_CHOICE, 1,
                QuestionDifficulty.MEDIUM, null, lessonId, null, assetId, source));
        AiDraft draft = new AiDraft(UUID.randomUUID(), DraftKind.QUESTIONS, DraftStatus.READY, author, request,
                "{\"revision\":0,\"items\":[{\"itemId\":\"" + itemId + "\",\"stem\":\"When does the garden open?\","
                        + "\"options\":[],\"answerSpec\":{\"type\":\"CHOICE\",\"correct\":\"A\"},\"explanation\":\"Reason\"}],"
                        + "\"rejected\":[]}", null, "test", "SOURCE-QUESTIONS-v3", Instant.now(), null, Instant.now(), null, null, null);
        when(drafts.findById(draft.getId())).thenReturn(Optional.of(draft));
        when(drafts.findByIdForUpdate(draft.getId())).thenReturn(Optional.of(draft));
        when(drafts.save(draft)).thenReturn(draft);
        return draft;
    }

    private ApproveQuestionDraftUseCase approve() {
        return new ApproveQuestionDraftUseCase(drafts, create, addVersion, json,
                Clock.fixed(Instant.parse("2026-12-11T00:00:00Z"), ZoneOffset.UTC), lessons, questions, stems, points, sources,
                new com.ieltspath.content.application.result.SectionQuestionRules(80, 20_000, 10, .8, .5, 3, 12, 400, 20));
    }

    private static List<UUID> orderOf(Lesson lesson) {
        return lesson.getBlocks().stream().sorted(Comparator.comparingInt(LessonBlock::getSortOrder)).map(LessonBlock::getId).toList();
    }

    @Test
    void theQuestionsJoinTheExerciseBlockThatFollowsThePassage() throws Exception {
        Lesson lesson = lesson(intro, passage, exercise, afterwards);
        AiDraft draft = draft(TEXT);

        approve().execute(author, draft.getId(), List.of(itemId), 0);

        var held = lesson.getBlocks().stream().filter(block -> block.getId().equals(exercise.getId())).findFirst().orElseThrow();
        assertThat(held.getQuestionVersionIds()).contains(versionId).hasSize(2);
        assertThat(lesson.getBlocks()).hasSize(4);
        verify(lessons).save(lesson);
    }

    @Test
    void whenNoExerciseBlockFollowsThePassageANewOneIsAddedRightBelowIt() throws Exception {
        Lesson lesson = lesson(intro, passage, afterwards);
        AiDraft draft = draft(TEXT);

        approve().execute(author, draft.getId(), List.of(itemId), 0);

        List<UUID> order = orderOf(lesson);
        assertThat(order).hasSize(4);
        assertThat(order.subList(0, 2)).containsExactly(intro.getId(), passage.getId());
        assertThat(order.get(3)).isEqualTo(afterwards.getId());
        var created = lesson.getBlocks().stream().filter(block -> block.getId().equals(order.get(2))).findFirst().orElseThrow();
        assertThat(created.getType()).isEqualTo(BlockType.EXERCISE);
        assertThat(created.getQuestionVersionIds()).containsExactly(versionId);
    }

    @Test
    void askingForANewBlockKeepsTheExistingExerciseBlockUntouched() throws Exception {
        Lesson lesson = lesson(intro, passage, exercise, afterwards);
        AiDraft draft = draft(TEXT);

        approve().execute(author, draft.getId(), List.of(itemId), 0, true);

        List<UUID> order = orderOf(lesson);
        assertThat(order).hasSize(5);
        assertThat(order.get(1)).isEqualTo(passage.getId());
        assertThat(order.get(3)).isEqualTo(exercise.getId());
        assertThat(lesson.getBlocks().stream().filter(block -> block.getId().equals(exercise.getId())).findFirst().orElseThrow()
                .getQuestionVersionIds()).hasSize(1);
    }

    @Test
    void aPassageThatChangedAfterTheQuestionsWereWrittenStopsTheApprovalBeforeAnyQuestionIsMade() throws Exception {
        lesson(intro, passage, exercise);
        AiDraft draft = draft("The garden opened at eight in the first draft of this passage.");

        assertThatThrownBy(() -> approve().execute(author, draft.getId(), List.of(itemId), 0))
                .isInstanceOfSatisfying(SectionDraftException.class, failure -> {
                    assertThat(failure.kind()).isEqualTo(SectionDraftException.Kind.CONFLICT);
                    assertThat(failure.code()).isEqualTo("LESSON_SOURCE_CHANGED");
                });
        verify(create, never()).execute(any());
        verify(lessons, never()).save(any(Lesson.class));
    }

    @Test
    void aPassageThatWasRemovedStopsTheApprovalToo() throws Exception {
        lesson(intro, exercise);
        AiDraft draft = draft(TEXT);
        when(sources.find(lessonId, assetId)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> approve().execute(author, draft.getId(), List.of(itemId), 0))
                .isInstanceOfSatisfying(SectionDraftException.class, failure -> assertThat(failure.code()).isEqualTo("LESSON_SOURCE_CHANGED"));
        verify(create, never()).execute(any());
    }
}
