package com.ieltspath.content.application.usecase;

import com.ieltspath.content.application.command.CreateTopicCommand;
import com.ieltspath.content.application.result.TopicResult;
import com.ieltspath.content.domain.aggregate.Topic;
import com.ieltspath.content.domain.exception.DuplicateCodeException;
import com.ieltspath.content.domain.exception.TopicNotFoundException;
import com.ieltspath.content.domain.repository.TopicRepository;
import com.ieltspath.content.domain.repository.CourseRepository;
import com.ieltspath.content.domain.exception.CourseNotFoundException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional
public class CreateTopicUseCase {

    private final TopicRepository topicRepository;
    private final CourseRepository courseRepository;

    public CreateTopicUseCase(TopicRepository topicRepository, CourseRepository courseRepository) {
        this.topicRepository = topicRepository;
        this.courseRepository = courseRepository;
    }

    public TopicResult execute(CreateTopicCommand command) {
        if (topicRepository.existsByCode(command.code())) {
            throw new DuplicateCodeException("Topic", command.code());
        }
        if (command.parentTopicId() != null) {
            topicRepository.findById(command.parentTopicId())
                    .orElseThrow(() -> new TopicNotFoundException(command.parentTopicId()));
        }

        if (command.courseId() != null) {
            courseRepository.findById(command.courseId())
                    .orElseThrow(() -> new CourseNotFoundException(command.courseId()));
            requireCourseSkill(command.skill());
        }
        TopicSortOrders.requireFree(topicRepository, command.parentTopicId(), command.courseId(), command.sortOrder(), null);

        Topic topic = Topic.create(
                command.parentTopicId(),
                command.code(),
                command.name(),
                command.sortOrder(),
                command.band(),
                command.skill(),
                command.description()
        );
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

    private void requireCourseSkill(com.ieltspath.content.domain.vo.Skill skill) {
        if (skill == null || skill == com.ieltspath.content.domain.vo.Skill.ALL) {
            throw new IllegalArgumentException("Chủ đề thuộc khóa học phải có đúng một kỹ năng");
        }
    }
}

