package com.ieltspath.library.application.usecase;

import com.ieltspath.library.application.command.CreateSavedVideoSegmentCommand;
import com.ieltspath.library.domain.exception.ConflictException;
import com.ieltspath.library.domain.exception.InvalidDataException;
import com.ieltspath.library.domain.repository.LearningVideoRepository;
import com.ieltspath.library.domain.repository.SavedVideoSegmentRepository;
import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class CreateSavedVideoSegmentUseCaseTest {
    private final SavedVideoSegmentRepository repository = mock(SavedVideoSegmentRepository.class);
    private final LearningVideoRepository learningVideoRepository = mock(LearningVideoRepository.class);
    private final CreateSavedVideoSegmentUseCase useCase = new CreateSavedVideoSegmentUseCase(repository, learningVideoRepository);

    @Test
    void duplicateSegmentConflictFromPortIsNotSwallowed() {
        UUID video = UUID.randomUUID();
        UUID segment = UUID.randomUUID();
        when(learningVideoRepository.existsSegmentInVideo(video, segment)).thenReturn(true);
        when(repository.save(any())).thenThrow(new ConflictException());

        assertThrows(ConflictException.class, () -> useCase.execute(new CreateSavedVideoSegmentCommand(
                UUID.randomUUID(),
                video,
                segment,
                "transcript",
                null
        )));
    }

    @Test
    void aFirstSaveIsStoredAndReturned() {
        UUID user = UUID.randomUUID();
        UUID video = UUID.randomUUID();
        UUID segment = UUID.randomUUID();
        when(learningVideoRepository.existsSegmentInVideo(video, segment)).thenReturn(true);
        when(repository.save(any())).thenAnswer(call -> call.getArgument(0));
        var saved = useCase.execute(new CreateSavedVideoSegmentCommand(user, video, segment, "transcript", null));
        assertEquals(user, saved.userId());
        assertEquals(segment, saved.segmentId());
        assertEquals("transcript", saved.transcriptSnapshot());
        verify(repository).save(any());
    }

    @Test
    void rejectsSegmentThatDoesNotBelongToVideo() {
        UUID user = UUID.randomUUID();
        UUID video = UUID.randomUUID();
        UUID segmentFromAnotherVideo = UUID.randomUUID();
        when(learningVideoRepository.existsSegmentInVideo(video, segmentFromAnotherVideo)).thenReturn(false);

        InvalidDataException ex = assertThrows(InvalidDataException.class, () -> useCase.execute(
                new CreateSavedVideoSegmentCommand(user, video, segmentFromAnotherVideo, "transcript", null)
        ));
        assertTrue(ex.getMessage().contains("Đoạn video"));
        verify(repository, never()).save(any());
    }
}
