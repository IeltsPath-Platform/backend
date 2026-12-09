package com.ieltspath.content.application.usecase;

import com.ieltspath.content.application.command.CountPracticeSetsCommand;
import com.ieltspath.content.application.command.CreateContentPackageCommand;
import com.ieltspath.content.application.command.SearchPracticeSetsCommand;
import com.ieltspath.content.application.port.LearningContentReader;
import com.ieltspath.content.domain.vo.MediaReferencePolicy;
import com.ieltspath.content.domain.exception.InvalidPackageLessonException;
import com.ieltspath.content.domain.exception.LessonNotFoundException;
import com.ieltspath.content.domain.exception.PackageVersionNotFoundException;
import com.ieltspath.content.domain.exception.TopicNotFoundException;
import com.ieltspath.content.domain.repository.ContentPackageRepository;
import com.ieltspath.content.domain.vo.PackageType;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.*;

class LearningContentUseCasesTest {
    private final LearningContentReader reader = mock(LearningContentReader.class);

    @Test
    void practiceSetSearchAppliesDefaults() {
        UUID kp = UUID.randomUUID();
        new SearchPracticeSetsUseCase(reader).execute(new SearchPracticeSetsCommand(kp, null, null, null, null));
        verify(reader).searchPracticeSets(kp, List.of(), 3, 1, null, null, false);
    }

    @Test
    void practiceSetSearchPassesTheShortWritingFlag() {
        UUID kp = UUID.randomUUID();
        new SearchPracticeSetsUseCase(reader).execute(
                new SearchPracticeSetsCommand(kp, null, 1, null, null, null, true));
        verify(reader).searchPracticeSets(kp, List.of(), 1, 1, null, null, true);
    }

    @Test
    void practiceSetSearchPassesExclusionsAndBounds() {
        UUID kp = UUID.randomUUID();
        List<UUID> exclude = List.of(UUID.randomUUID());
        UUID lesson = UUID.randomUUID();
        new SearchPracticeSetsUseCase(reader).execute(new SearchPracticeSetsCommand(kp, exclude, 4, 10, lesson));
        verify(reader).searchPracticeSets(kp, exclude, 4, 10, lesson, null, false);
    }

    @Test
    void practiceSetSearchPassesTrapCode() {
        UUID kp = UUID.randomUUID();
        new SearchPracticeSetsUseCase(reader).execute(
                new SearchPracticeSetsCommand(kp, List.of(), 3, 5, null, "TFNG_NG_AS_FALSE"));
        verify(reader).searchPracticeSets(kp, List.of(), 3, 5, null, "TFNG_NG_AS_FALSE", false);
    }

    @Test
    void practiceSetSearchRejectsInvalidInputWithoutQuerying() {
        SearchPracticeSetsUseCase useCase = new SearchPracticeSetsUseCase(reader);
        UUID kp = UUID.randomUUID();
        assertThrows(IllegalArgumentException.class,
                () -> useCase.execute(new SearchPracticeSetsCommand(null, null, null, null, null)));
        assertThrows(IllegalArgumentException.class,
                () -> useCase.execute(new SearchPracticeSetsCommand(kp, null, null, 11, null)));
        assertThrows(IllegalArgumentException.class,
                () -> useCase.execute(new SearchPracticeSetsCommand(kp, null, 0, null, null)));
        verify(reader, never()).searchPracticeSets(any(), any(), anyInt(), anyInt(), any(), any(), anyBoolean());
    }

    @Test
    void topicSequenceUsesTheSearchDefaultForPracticeSets() {
        new GetTopicSequenceUseCase(reader).execute();
        verify(reader).topicSequence(SearchPracticeSetsUseCase.DEFAULT_MIN_QUESTIONS, false);
    }

    @Test
    void topicSequenceForwardsOptionalTrapRequest() {
        new GetTopicSequenceUseCase(reader).execute(true);
        verify(reader).topicSequence(SearchPracticeSetsUseCase.DEFAULT_MIN_QUESTIONS, true);
    }

    @Test
    void unknownTopicLessonOrVersionIsNotFound() {
        UUID id = UUID.randomUUID();
        when(reader.activeTopicExists(id)).thenReturn(false);
        when(reader.publishedLesson(id)).thenReturn(Optional.empty());
        when(reader.publishedPackageVersion(id)).thenReturn(Optional.empty());

        assertThrows(TopicNotFoundException.class, () -> new GetTopicLessonsUseCase(reader).execute(id));
        assertThrows(TopicNotFoundException.class, () -> new GetTopicTestPackagesUseCase(reader).execute(id));
        assertThrows(LessonNotFoundException.class, () -> new GetLessonContentUseCase(reader, new MediaReferencePolicy("")).execute(id));
        assertThrows(PackageVersionNotFoundException.class,
                () -> new GetPackageVersionContentUseCase(reader, new MediaReferencePolicy("")).execute(id));
        verify(reader, never()).publishedLessons(id);
        verify(reader, never()).publishedTestPackages(id);
    }

    @Test
    void topicTestPackagesCannotBeCreatedThroughTheApi() {
        ContentPackageRepository packages = mock(ContentPackageRepository.class);
        assertThrows(IllegalArgumentException.class, () -> new CreateContentPackageUseCase(packages, reader).execute(
                new CreateContentPackageCommand("X9", "Test", PackageType.TOPIC_TEST, null, null)));
        verifyNoInteractions(packages);
    }

    @Test
    void unknownLessonOrTopicPracticeIsNotFound() {
        UUID id = UUID.randomUUID();
        when(reader.publishedLessonExists(id)).thenReturn(false);
        when(reader.activeTopicExists(id)).thenReturn(false);

        assertThrows(LessonNotFoundException.class, () -> new GetLessonPracticeSetsUseCase(reader).execute(id));
        assertThrows(TopicNotFoundException.class, () -> new GetTopicPracticeSetsUseCase(reader).execute(id));
        verify(reader, never()).lessonPracticeSets(id);
        verify(reader, never()).topicPracticeSets(id);
    }

    @Test
    void availabilityAppliesDefaultsDeduplicatesAndRejectsInvalidInput() {
        CountAvailablePracticeSetsUseCase useCase = new CountAvailablePracticeSetsUseCase(reader);
        UUID kp = UUID.randomUUID();

        useCase.execute(new CountPracticeSetsCommand(List.of(kp, kp), null, null));
        verify(reader).countEligiblePracticeSets(List.of(kp), List.of(), 3, false);

        useCase.execute(new CountPracticeSetsCommand(List.of(kp), null, 1, true));
        verify(reader).countEligiblePracticeSets(List.of(kp), List.of(), 1, true);

        List<UUID> tooMany = java.util.stream.Stream.generate(UUID::randomUUID).limit(51).toList();
        assertThrows(IllegalArgumentException.class,
                () -> useCase.execute(new CountPracticeSetsCommand(tooMany, null, null)));
        assertThrows(IllegalArgumentException.class, () -> useCase.execute(new CountPracticeSetsCommand(List.of(), null, null)));
        assertThrows(IllegalArgumentException.class, () -> useCase.execute(new CountPracticeSetsCommand(List.of(kp), null, 0)));
        verify(reader, times(2)).countEligiblePracticeSets(any(), any(), anyInt(), anyBoolean());
    }

    @Test
    void aPackageCanJoinOnlyAnExistingLessonAndOnlyAsAPracticeSet() {
        ContentPackageRepository packages = mock(ContentPackageRepository.class);
        UUID lesson = UUID.randomUUID();
        CreateContentPackageUseCase useCase = new CreateContentPackageUseCase(packages, reader);
        when(reader.lessonExists(lesson)).thenReturn(false);
        assertThrows(InvalidPackageLessonException.class, () -> useCase.execute(
                new CreateContentPackageCommand("PS-NEW", "Practice", PackageType.PRACTICE_SET, null, lesson)));

        when(reader.lessonExists(lesson)).thenReturn(true);
        assertThrows(InvalidPackageLessonException.class, () -> useCase.execute(
                new CreateContentPackageCommand("MT-NEW", "Mock", PackageType.MOCK_TEST, null, lesson)));
        verify(packages, never()).save(any());

        when(packages.save(any())).thenAnswer(call -> call.getArgument(0));
        assertEquals(lesson, useCase.execute(new CreateContentPackageCommand("PS-NEW", "Practice",
                PackageType.PRACTICE_SET, null, lesson)).lessonId());
    }
}
