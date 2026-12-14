package com.ieltspath.content.application.usecase;

import com.ieltspath.content.application.port.LessonSourceStore;
import com.ieltspath.content.domain.aggregate.KnowledgePoint;
import com.ieltspath.content.domain.exception.LessonNotFoundException;
import com.ieltspath.content.domain.repository.KnowledgePointRepository;
import com.ieltspath.content.domain.repository.LessonAuthoringRepository;
import com.ieltspath.content.domain.vo.KnowledgePointKind;
import com.ieltspath.content.domain.vo.LessonAuthoringSnapshot;
import com.ieltspath.content.domain.vo.LessonStatus;
import com.ieltspath.content.domain.vo.Skill;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class LessonQuestionSourcesUseCaseTest {
    private final UUID lessonId = UUID.randomUUID();
    private final LessonAuthoringRepository lessons = mock(LessonAuthoringRepository.class);
    private final KnowledgePointRepository points = mock(KnowledgePointRepository.class);
    private final LessonSourceStore sources = mock(LessonSourceStore.class);
    private final LessonQuestionSourcesUseCase useCase = new LessonQuestionSourcesUseCase(lessons, points, sources);

    private KnowledgePoint point(Skill skill, KnowledgePointKind kind) {
        KnowledgePoint point = mock(KnowledgePoint.class);
        when(point.getId()).thenReturn(UUID.randomUUID());
        when(point.getSkill()).thenReturn(skill);
        when(point.getKind()).thenReturn(kind);
        return point;
    }

    @Test
    void saysWhichKindOfSourceEachPointOfTheLessonIsWrittenFrom() {
        KnowledgePoint reading = point(Skill.READING, KnowledgePointKind.STRATEGY);
        KnowledgePoint listening = point(Skill.LISTENING, KnowledgePointKind.STRATEGY);
        KnowledgePoint grammar = point(Skill.WRITING, KnowledgePointKind.GRAMMAR);
        KnowledgePoint readingVocabulary = point(Skill.READING, KnowledgePointKind.VOCABULARY);
        KnowledgePoint all = point(Skill.ALL, KnowledgePointKind.STRATEGY);
        var ids = List.of(reading.getId(), listening.getId(), grammar.getId(), readingVocabulary.getId(), all.getId());
        when(lessons.findSnapshotById(lessonId)).thenReturn(Optional.of(new LessonAuthoringSnapshot(lessonId, UUID.randomUUID(),
                "L-1", "Lesson", null, null, 10, 0, LessonStatus.DRAFT, Instant.now(), Instant.now(), ids, List.of())));
        when(points.findByIds(ids)).thenReturn(List.of(reading, listening, grammar, readingVocabulary, all));
        var source = new LessonSourceStore.Source(UUID.randomUUID(), UUID.randomUUID(), 1, "PASSAGE", "text", List.of());
        when(sources.eligible(lessonId)).thenReturn(List.of(source));

        var found = useCase.execute(lessonId);

        assertThat(found.sources()).containsExactly(source);
        assertThat(found.points()).extracting(LessonQuestionSourcesUseCase.PointSource::sourceType)
                .containsExactly("PASSAGE", "TRANSCRIPT", null, null, null);
    }

    @Test
    void aLessonThatDoesNotExistIsNotFound() {
        when(lessons.findSnapshotById(lessonId)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> useCase.execute(lessonId)).isInstanceOf(LessonNotFoundException.class);
    }
}
