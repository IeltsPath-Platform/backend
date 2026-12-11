package com.ieltspath.content.application.usecase;

import com.ieltspath.content.application.port.LessonSourceStore;
import com.ieltspath.content.application.service.QuestionSourcePolicy;
import com.ieltspath.content.domain.aggregate.KnowledgePoint;
import com.ieltspath.content.domain.exception.LessonNotFoundException;
import com.ieltspath.content.domain.repository.KnowledgePointRepository;
import com.ieltspath.content.domain.repository.LessonAuthoringRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

/**
 * What an author needs to ask for questions in a lesson: the passages and transcripts the lesson holds, and for each
 * knowledge point of the lesson whether its questions are written from one of them.
 */
@Service
public class LessonQuestionSourcesUseCase {

    /** {@code sourceType} is PASSAGE, TRANSCRIPT, or null when the point is not practised on a text. */
    public record PointSource(UUID knowledgePointId, String sourceType) {
    }

    public record Sources(List<LessonSourceStore.Source> sources, List<PointSource> points) {
    }

    private final LessonAuthoringRepository lessons;
    private final KnowledgePointRepository knowledgePoints;
    private final LessonSourceStore sources;

    public LessonQuestionSourcesUseCase(LessonAuthoringRepository lessons, KnowledgePointRepository knowledgePoints,
                                        LessonSourceStore sources) {
        this.lessons = lessons;
        this.knowledgePoints = knowledgePoints;
        this.sources = sources;
    }

    @Transactional(readOnly = true)
    public Sources execute(UUID lessonId) {
        var lesson = lessons.findSnapshotById(lessonId).orElseThrow(() -> new LessonNotFoundException(lessonId));
        List<PointSource> points = knowledgePoints.findByIds(lesson.knowledgePointIds()).stream()
                .map(point -> new PointSource(point.getId(), QuestionSourcePolicy.sourceType(point))).toList();
        return new Sources(sources.eligible(lessonId), points);
    }
}
