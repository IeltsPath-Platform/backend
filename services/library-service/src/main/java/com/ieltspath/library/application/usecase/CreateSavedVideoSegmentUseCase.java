package com.ieltspath.library.application.usecase;

import com.ieltspath.library.application.command.CreateSavedVideoSegmentCommand;
import com.ieltspath.library.application.result.SavedVideoSegmentResult;
import com.ieltspath.library.domain.aggregate.SavedVideoSegment;
import com.ieltspath.library.domain.exception.InvalidDataException;
import com.ieltspath.library.domain.repository.LearningVideoRepository;
import com.ieltspath.library.domain.repository.SavedVideoSegmentRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class CreateSavedVideoSegmentUseCase {
    private final SavedVideoSegmentRepository repository;
    private final LearningVideoRepository learningVideoRepository;

    @Transactional
    public SavedVideoSegmentResult execute(CreateSavedVideoSegmentCommand command) {
        if (!learningVideoRepository.existsSegmentInVideo(command.videoId(), command.segmentId())) {
            throw new InvalidDataException("Đoạn video không thuộc video đã chọn hoặc không tồn tại");
        }
        return SavedVideoSegmentResult.from(repository.save(SavedVideoSegment.create(
                command.userId(),
                command.videoId(),
                command.segmentId(),
                command.transcriptSnapshot(),
                command.note()
        )));
    }
}
