package com.ieltspath.content.application.usecase;

import com.ieltspath.content.application.command.UpdateTopicCommand;
import com.ieltspath.content.application.result.TopicResult;
import com.ieltspath.content.domain.aggregate.Topic;
import com.ieltspath.content.domain.exception.TopicNotFoundException;
import com.ieltspath.content.domain.repository.TopicRepository;
import com.ieltspath.content.domain.repository.CourseRepository;
import com.ieltspath.content.domain.exception.CourseNotFoundException;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional
public class UpdateTopicUseCase {

    private final TopicRepository topicRepository;
    private final CourseRepository courseRepository;

    public UpdateTopicUseCase(TopicRepository topicRepository) {
        this(topicRepository, null);
    }

    @Autowired
    public UpdateTopicUseCase(TopicRepository topicRepository, CourseRepository courseRepository) {
        this.topicRepository = topicRepository;
        this.courseRepository = courseRepository;
    }

    public TopicResult execute(UpdateTopicCommand command) {
        Topic topic = topicRepository.findById(command.id())
                .orElseThrow(() -> new TopicNotFoundException(command.id()));

        if (command.parentTopicId() != null && !command.parentTopicId().equals(topic.getParentTopicId())) {
            topicRepository.findById(command.parentTopicId())
                    .orElseThrow(() -> new TopicNotFoundException(command.parentTopicId()));
        }

        if (command.courseId() != null) {
            courseRepository.findById(command.courseId())
                    .orElseThrow(() -> new CourseNotFoundException(command.courseId()));
        }
        if (command.courseId() != null || topic.getCourseId() != null) {
            var effectiveSkill = command.skill() == null ? topic.getSkill() : command.skill();
            if (effectiveSkill == null || effectiveSkill == com.ieltspath.content.domain.vo.Skill.ALL) {
                throw new IllegalArgumentException("Chủ đề thuộc khóa học phải có đúng một kỹ năng");
            }
        }

        var targetCourseId = command.courseId() != null ? command.courseId() : topic.getCourseId();
        boolean moved = !java.util.Objects.equals(command.parentTopicId(), topic.getParentTopicId())
                || !java.util.Objects.equals(targetCourseId, topic.getCourseId())
                || command.sortOrder() != topic.getSortOrder();
        if (moved) {
            TopicSortOrders.requireFree(topicRepository, command.parentTopicId(), targetCourseId, command.sortOrder(),
                    topic.getId());
        }

        topic.update(command.parentTopicId(), command.name(), command.sortOrder(), command.status(),
                command.band(), command.description());
        if (command.skill() != null && command.skill() != topic.getSkill()) {
            topic.changeSkill(command.skill());
        }
        if (command.courseId() != null) topic.assignCourse(command.courseId());
        Topic saved = topicRepository.save(topic);

        return new TopicResult(
                saved.getId(),
                saved.getParentTopicId(),
                saved.getCode(),
                saved.getName(),
                saved.getSortOrder(),
                saved.getStatus(),
                saved.getCreatedAt(),
                saved.getUpdatedAt(),
                saved.getBand(),
                saved.getSkill(),
                saved.getCourseId(),
                saved.getDescription()
        );
    }
}

