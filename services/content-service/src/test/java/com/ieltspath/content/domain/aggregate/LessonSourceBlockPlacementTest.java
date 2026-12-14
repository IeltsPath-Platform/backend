package com.ieltspath.content.domain.aggregate;

import com.ieltspath.content.domain.exception.LessonBlockInvalidException;
import com.ieltspath.content.domain.vo.BlockType;
import com.ieltspath.content.domain.vo.LessonStatus;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Questions written from a passage belong in an exercise block that follows it with no other asset in between. */
class LessonSourceBlockPlacementTest {
    private final UUID lessonId = UUID.randomUUID();
    private final LessonBlock intro = block(BlockType.TEXT, 1);
    private final LessonBlock firstPassage = block(BlockType.ASSET, 2);
    private final LessonBlock firstExercise = block(BlockType.EXERCISE, 3);
    private final LessonBlock secondPassage = block(BlockType.ASSET, 4);
    private final LessonBlock secondExercise = block(BlockType.EXERCISE, 5);
    private final LessonBlock thirdExercise = block(BlockType.EXERCISE, 6);
    private final Lesson lesson = new Lesson(lessonId, UUID.randomUUID(), "L-1", "Lesson", null, null, 10, 0,
            LessonStatus.DRAFT, Instant.now(),
            List.of(thirdExercise, intro, secondExercise, firstPassage, firstExercise, secondPassage), List.of());

    private LessonBlock block(BlockType type, int sortOrder) {
        return switch (type) {
            case TEXT -> LessonBlock.create(lessonId, type, sortOrder, "text", null, List.of(), List.of(), List.of());
            case ASSET -> LessonBlock.create(lessonId, type, sortOrder, null, UUID.randomUUID(), List.of(), List.of(), List.of());
            default -> LessonBlock.create(lessonId, type, sortOrder, null, null, List.of(), List.of(UUID.randomUUID()), List.of());
        };
    }

    @Test
    void theRequestedBlockIsUsedWhenItFollowsTheSource() {
        assertThat(lesson.exerciseBlockFor(secondPassage.getId(), thirdExercise.getId(), Set.of()))
                .contains(thirdExercise);
    }

    @Test
    void theFirstBlockAfterTheSourceIsUsedWhenTheRequestedOneBelongsToAnotherSource() {
        assertThat(lesson.exerciseBlockFor(secondPassage.getId(), firstExercise.getId(), Set.of()))
                .contains(secondExercise);
        assertThat(lesson.exerciseBlockFor(firstPassage.getId(), null, Set.of())).contains(firstExercise);
    }

    @Test
    void aBlockWithAWritingQuestionTakesNothingElse() {
        assertThat(lesson.exerciseBlockFor(secondPassage.getId(), null, Set.of(secondExercise.getId())))
                .contains(thirdExercise);
        assertThat(lesson.exerciseBlockFor(firstPassage.getId(), null, Set.of(firstExercise.getId()))).isEmpty();
    }

    @Test
    void thereIsNoBlockWhenAnotherAssetComesRightAfterTheSource() {
        Lesson crowded = new Lesson(lessonId, UUID.randomUUID(), "L-2", "Lesson", null, null, 10, 0, LessonStatus.DRAFT,
                Instant.now(), List.of(firstPassage, secondPassage, secondExercise), List.of());

        assertThat(crowded.exerciseBlockFor(firstPassage.getId(), null, Set.of())).isEmpty();
    }

    @Test
    void aSourceBlockThatIsNotInTheLessonIsRefused() {
        assertThatThrownBy(() -> lesson.exerciseBlockFor(UUID.randomUUID(), null, Set.of()))
                .isInstanceOf(LessonBlockInvalidException.class);
    }

    @Test
    void aNewExerciseBlockGoesRightAfterItsSourceAndTheBlocksBehindItMoveDown() {
        LessonBlock created = block(BlockType.EXERCISE, 99);

        lesson.addExerciseAfter(firstPassage.getId(), created);

        assertThat(lesson.getBlocks().stream().sorted(java.util.Comparator.comparingInt(LessonBlock::getSortOrder)).map(LessonBlock::getId))
                .containsExactly(intro.getId(), firstPassage.getId(), created.getId(), firstExercise.getId(),
                        secondPassage.getId(), secondExercise.getId(), thirdExercise.getId());
        assertThat(lesson.getBlocks()).extracting(LessonBlock::getSortOrder).doesNotHaveDuplicates().allMatch(order -> order >= 0);
    }

    @Test
    void blocksSeededBeforeTheFirstOneKeepTheirPlaceWhenTheBlocksAreRenumbered() {
        // Seeded vocabulary blocks sit at a negative position; the learner sees them first.
        LessonBlock vocabulary = new LessonBlock(UUID.randomUUID(), lessonId, BlockType.VOCABULARY, -1, null, null,
                List.of(UUID.randomUUID()), List.of(), List.of());
        Lesson seeded = new Lesson(lessonId, UUID.randomUUID(), "L-3", "Lesson", null, null, 10, 0, LessonStatus.DRAFT,
                Instant.now(), List.of(vocabulary, firstPassage, firstExercise), List.of());
        LessonBlock created = block(BlockType.EXERCISE, 99);

        seeded.addExerciseAfter(firstPassage.getId(), created);

        var ordered = seeded.getBlocks().stream().sorted(java.util.Comparator.comparingInt(LessonBlock::getSortOrder)).toList();
        assertThat(ordered).extracting(LessonBlock::getId)
                .containsExactly(vocabulary.getId(), firstPassage.getId(), created.getId(), firstExercise.getId());
        assertThat(ordered).extracting(LessonBlock::getSortOrder).containsExactly(0, 1, 2, 3);
    }

    @Test
    void aNewExerciseBlockAfterTheLastBlockKeepsTheOrderOfTheOthers() {
        LessonBlock created = block(BlockType.EXERCISE, 99);

        lesson.addExerciseAfter(thirdExercise.getId(), created);

        var ordered = lesson.getBlocks().stream().sorted(java.util.Comparator.comparingInt(LessonBlock::getSortOrder)).toList();
        assertThat(ordered.getLast().getId()).isEqualTo(created.getId());
        assertThat(ordered).hasSize(7);
    }
}
