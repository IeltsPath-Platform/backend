package com.ieltspath.content.application.usecase;

import com.ieltspath.content.application.exception.VocabularyServiceUnavailableException;
import com.ieltspath.content.application.port.LessonSourceStore;
import com.ieltspath.content.application.port.VocabularySenseLookup;
import com.ieltspath.content.application.result.LessonAuthoringResult;
import com.ieltspath.content.domain.exception.LessonBlockInvalidException;
import com.ieltspath.content.domain.exception.LessonExerciseLockedException;
import com.ieltspath.content.domain.exception.LessonNotPublishableException;
import com.ieltspath.content.domain.exception.QuestionAlreadyOwnedException;
import com.ieltspath.content.domain.aggregate.Lesson;
import com.ieltspath.content.domain.aggregate.LessonBlock;
import com.ieltspath.content.domain.repository.LessonAuthoringRepository;
import com.ieltspath.content.domain.vo.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class LessonAuthoringUseCaseTest {
    private final LessonAuthoringRepository repository = mock(LessonAuthoringRepository.class);
    private final VocabularySenseLookup vocabulary = mock(VocabularySenseLookup.class);
    private final LessonAuthoringUseCase useCase = new LessonAuthoringUseCase(repository, vocabulary);
    private final LessonSourceStore sources = mock(LessonSourceStore.class);
    private final LessonAuthoringUseCase withSources = new LessonAuthoringUseCase(repository, vocabulary, null, null, sources);
    private final UUID lessonId = UUID.randomUUID();
    private final UUID blockId = UUID.randomUUID();

    @BeforeEach void stubLesson() { when(repository.lockAndFindById(lessonId)).thenReturn(Optional.of(lesson(LessonStatus.PUBLISHED, exerciseBlock()))); }

    @Test void locksExerciseQuestionsOnPublishedLesson() {
        assertThatThrownBy(() -> useCase.updateBlock(lessonId, blockId, BlockType.EXERCISE, null, null, null, List.of(), List.of(UUID.randomUUID()), List.of()))
                .isInstanceOf(LessonExerciseLockedException.class);
        verify(repository, never()).save(any(Lesson.class));
    }

    @Test void locksAddingExerciseBlockToPublishedLesson() {
        assertThatThrownBy(() -> useCase.addBlock(lessonId, BlockType.EXERCISE, null, null, null,
                List.of(), List.of(UUID.randomUUID()), List.of()))
                .isInstanceOf(LessonExerciseLockedException.class);
        verify(repository, never()).save(any(Lesson.class));
    }

    @Test void refusesKnowledgePointsFromAnotherSkillForCourseLessons() {
        UUID point = UUID.randomUUID();
        when(repository.courseTopicSkillForLesson(lessonId)).thenReturn(Optional.of(Skill.READING));
        when(repository.knowledgePointSkills(List.of(point))).thenReturn(java.util.Map.of(point, Skill.WRITING));

        assertThatThrownBy(() -> useCase.knowledgePoints(lessonId, List.of(point)))
                .isInstanceOf(LessonBlockInvalidException.class).hasMessageContaining("cùng kỹ năng");
        verify(repository, never()).save(any(Lesson.class));
    }

    @Test void refusesToAddAQuestionThatBelongsToAnotherLessonOrAPackage() {
        UUID owned = UUID.randomUUID();
        UUID free = UUID.randomUUID();
        when(repository.lockAndFindById(lessonId)).thenReturn(Optional.of(lesson(LessonStatus.DRAFT)));
        when(repository.questionVersionsOwnedElsewhere(null, List.of(owned, free))).thenReturn(List.of(owned));

        assertThatThrownBy(() -> useCase.addBlock(lessonId, BlockType.EXERCISE, null, null, null,
                List.of(), List.of(owned, free), List.of()))
                .isInstanceOfSatisfying(QuestionAlreadyOwnedException.class,
                        failure -> assertThat(failure.getQuestionVersionIds()).containsExactly(owned));
        verify(repository, never()).save(any(Lesson.class));
    }

    @Test void checksTheQuestionsOfAnEditedBlockAgainstEveryOtherBlock() {
        UUID owned = UUID.randomUUID();
        when(repository.lockAndFindById(lessonId)).thenReturn(Optional.of(lesson(LessonStatus.DRAFT, exerciseBlock())));
        when(repository.questionVersionsOwnedElsewhere(blockId, List.of(owned))).thenReturn(List.of(owned));

        assertThatThrownBy(() -> useCase.updateBlock(lessonId, blockId, BlockType.EXERCISE, null, null, null,
                List.of(), List.of(owned), List.of()))
                .isInstanceOf(QuestionAlreadyOwnedException.class);
        verify(repository, never()).save(any(Lesson.class));
    }

    @Test void refusesAStaleExerciseQuestionSnapshotBeforeReplacingTheBlock() {
        UUID expected = UUID.randomUUID();
        assertThatThrownBy(() -> useCase.updateBlock(lessonId, blockId, BlockType.EXERCISE, null, null, null,
                List.of(), List.of(UUID.randomUUID()), List.of(), List.of(expected)))
                .isInstanceOfSatisfying(com.ieltspath.content.application.exception.SectionDraftException.class,
                        failure -> assertThat(failure.code()).isEqualTo("BLOCK_CHANGED"));
        verify(repository, never()).save(any(Lesson.class));
    }

    @Test void doesNotCheckOwnershipForABlockWithoutQuestions() {
        when(repository.lockAndFindById(lessonId)).thenReturn(Optional.of(lesson(LessonStatus.DRAFT)));

        // The block is saved; reading the lesson back is not stubbed, which is all this test lets fail.
        assertThatThrownBy(() -> useCase.addBlock(lessonId, BlockType.TEXT, null, "text", null,
                List.of(), List.of(), List.of()));
        verify(repository, never()).questionVersionsOwnedElsewhere(any(), any());
    }

    @Test void placesANewBlockAfterTheLastOneEvenWhenTheLessonWasNumberedFromOne() {
        // Seeded lessons number their blocks 1, 2, 3; the new block used to take the number of blocks (3) and collide.
        when(repository.lockAndFindById(lessonId)).thenReturn(Optional.of(
                lesson(LessonStatus.DRAFT, textBlockAt(1), textBlockAt(2), textBlockAt(3))));

        // The block is saved; reading the lesson back is not stubbed, which is all this test lets fail.
        assertThatThrownBy(() -> useCase.addBlock(lessonId, BlockType.TEXT, null, "text", null,
                List.of(), List.of(), List.of()));

        var saved = org.mockito.ArgumentCaptor.forClass(Lesson.class);
        verify(repository).save(saved.capture());
        assertThat(saved.getValue().getBlocks()).extracting(LessonBlock::getSortOrder).containsExactly(1, 2, 3, 4);
    }

    @Test void storesAPastedPassageAndAddsItToTheLessonAsAnAssetBlock() {
        UUID assetId = UUID.randomUUID();
        when(repository.lockAndFindById(lessonId)).thenReturn(Optional.of(lesson(LessonStatus.DRAFT, textBlockAt(1))));
        when(sources.createPassage("A short passage.")).thenReturn(assetId);

        // The block is saved; reading the lesson back is not stubbed, which is all this test lets fail.
        assertThatThrownBy(() -> withSources.addPassage(lessonId, "  A short passage.\r\n", null));

        var saved = org.mockito.ArgumentCaptor.forClass(Lesson.class);
        verify(repository).save(saved.capture());
        var added = saved.getValue().getBlocks().getLast();
        assertThat(added.getType()).isEqualTo(BlockType.ASSET);
        assertThat(added.getAssetId()).isEqualTo(assetId);
        assertThat(added.getSortOrder()).isEqualTo(2);
    }

    @Test void storesNothingForALessonThatDoesNotExist() {
        when(repository.lockAndFindById(lessonId)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> withSources.addPassage(lessonId, "A passage.", null))
                .isInstanceOf(com.ieltspath.content.domain.exception.LessonNotFoundException.class);
        verify(sources, never()).createPassage(anyString());
    }

    @Test void refusesAnEmptyOrTooLongPassageWithoutStoringAnything() {
        assertThatThrownBy(() -> withSources.addPassage(lessonId, "   \n ", null))
                .isInstanceOf(LessonBlockInvalidException.class);
        assertThatThrownBy(() -> withSources.addPassage(lessonId, "x".repeat(LessonAuthoringUseCase.MAX_PASSAGE_CHARS + 1), null))
                .isInstanceOf(LessonBlockInvalidException.class);
        verify(sources, never()).createPassage(anyString());
        verify(repository, never()).save(any(Lesson.class));
    }

    @Test void storesAnUploadedRecordingWithItsTranscriptAndAddsItAsAnAssetBlock() {
        UUID assetId = UUID.randomUUID();
        UUID point = UUID.randomUUID();
        Lesson lesson = lesson(LessonStatus.DRAFT, textBlockAt(1));
        lesson.replaceKnowledgePoints(List.of(point, UUID.randomUUID()));
        when(repository.lockAndFindById(lessonId)).thenReturn(Optional.of(lesson));
        when(sources.createAudio("content-audio/a/b.mp3", 61, "My name is Lan.")).thenReturn(assetId);

        // The lesson snapshot read back at the end is not stubbed; what matters is what was saved before it.
        assertThatThrownBy(() -> withSources.addAudio(lessonId, "content-audio/a/b.mp3", 61, "  My name is Lan.\r\n", List.of(point)));

        var saved = org.mockito.ArgumentCaptor.forClass(Lesson.class);
        verify(repository).save(saved.capture());
        LessonBlock added = saved.getValue().getBlocks().getLast();
        assertThat(added.getType()).isEqualTo(BlockType.ASSET);
        assertThat(added.getAssetId()).isEqualTo(assetId);
        assertThat(added.getKnowledgePointIds()).containsExactly(point);
    }

    @Test void aSourceCannotBeTiedToAPointTheLessonDoesNotTeach() {
        when(repository.lockAndFindById(lessonId)).thenReturn(Optional.of(lesson(LessonStatus.DRAFT, textBlockAt(1))));

        assertThatThrownBy(() -> withSources.addPassage(lessonId, "A passage.", List.of(UUID.randomUUID())))
                .isInstanceOf(LessonBlockInvalidException.class).hasMessageContaining("của bài học");
        verify(repository, never()).save(any(Lesson.class));
    }

    @Test void refusesARecordingWithoutATranscriptOrWithABadKeyOrLength() {
        assertThatThrownBy(() -> withSources.addAudio(lessonId, "content-audio/a/b.mp3", 61, "  ", null))
                .isInstanceOf(LessonBlockInvalidException.class);
        assertThatThrownBy(() -> withSources.addAudio(lessonId, "content-audio/a/b.mp3", 0, "Text", null))
                .isInstanceOf(LessonBlockInvalidException.class);
        assertThatThrownBy(() -> withSources.addAudio(lessonId, "../secret.mp3", 61, "Text", null));
        verify(sources, never()).createAudio(any(), anyInt(), any());
        verify(repository, never()).save(any(Lesson.class));
    }

    @Test void rejectsBlockThatDoesNotBelongToLesson() {
        assertThatThrownBy(() -> useCase.updateBlock(lessonId, UUID.randomUUID(), BlockType.TEXT, null, "text", null,
                List.of(), List.of(), List.of()))
                .isInstanceOf(LessonBlockInvalidException.class);
    }

    @Test void rejectsPublicationWhenRepositoryReportsViolations() {
        when(repository.publicationViolations(lessonId)).thenReturn(List.of("LESSON_HAS_NO_ACTIVE_KP"));
        assertThatThrownBy(() -> useCase.publish(lessonId)).isInstanceOf(LessonNotPublishableException.class);
        verify(repository, never()).save(any(Lesson.class));
    }

    @Test void mapsLibraryFailureToServiceUnavailableForPublish() {
        UUID senseId = UUID.randomUUID();
        Lesson lesson = lesson(LessonStatus.DRAFT);
        lesson.addBlock(LessonBlock.create(lessonId, BlockType.VOCABULARY, 0, null, null,
                List.of(senseId), List.of(), List.of()));
        when(repository.lockAndFindById(lessonId)).thenReturn(Optional.of(lesson));
        when(repository.publicationViolations(lessonId)).thenReturn(List.of());
        when(vocabulary.findActiveSenseIds(List.of(senseId))).thenThrow(new VocabularyServiceUnavailableException(new RuntimeException()));
        assertThatThrownBy(() -> useCase.publish(lessonId)).isInstanceOf(VocabularyServiceUnavailableException.class);
        verify(repository, never()).save(any(Lesson.class));
    }

    private Lesson lesson(LessonStatus status, LessonBlock... blocks) {
        return new Lesson(lessonId, UUID.randomUUID(), "L-1", "Lesson", null, null, 10, 0, status,
                Instant.now(), List.of(blocks), List.of(UUID.randomUUID()));
    }
    private LessonBlock textBlockAt(int sortOrder) {
        return new LessonBlock(UUID.randomUUID(), lessonId, BlockType.TEXT, sortOrder, "text", null, List.of(),
                List.of(), List.of());
    }
    private LessonBlock exerciseBlock() {
        return new LessonBlock(blockId, lessonId, BlockType.EXERCISE, 0, null, null, List.of(),
                List.of(UUID.randomUUID()), List.of());
    }
}
