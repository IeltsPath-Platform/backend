package com.ieltspath.content.application.usecase;

import com.ieltspath.content.domain.aggregate.Topic;
import com.ieltspath.content.domain.exception.TopicSortOrderTakenException;
import com.ieltspath.content.domain.repository.TopicRepository;

import java.util.List;
import java.util.Objects;
import java.util.UUID;

/**
 * Sort order is a position among siblings, so it must be unique within one parent; root topics are siblings only inside
 * the same course (those without a course form their own group). A clash is refused rather than resolved by moving
 * another author's topic.
 */
final class TopicSortOrders {

    private TopicSortOrders() {
    }

    static void requireFree(TopicRepository topics, UUID parentTopicId, UUID courseId, int sortOrder, UUID exceptTopicId) {
        List<Topic> siblings = parentTopicId == null ? rootsOfCourse(topics, courseId) : topics.findByParentTopicId(parentTopicId);
        boolean taken = siblings.stream()
                .anyMatch(sibling -> sibling.getSortOrder() == sortOrder && !sibling.getId().equals(exceptTopicId));
        if (taken) {
            throw new TopicSortOrderTakenException(sortOrder);
        }
    }

    static List<Topic> rootsOfCourse(TopicRepository topics, UUID courseId) {
        return topics.findRootTopics().stream().filter(topic -> Objects.equals(topic.getCourseId(), courseId)).toList();
    }
}
