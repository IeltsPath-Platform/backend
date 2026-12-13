package com.ieltspath.content.application.usecase;

import com.ieltspath.content.domain.exception.TopicSortOrderTakenException;
import com.ieltspath.content.domain.repository.TopicRepository;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class TopicSortOrdersTest {

    private final TopicRepository topics = mock(TopicRepository.class);
    private final UUID parent = UUID.randomUUID();

    @Test
    void siblingWithTheSameOrderRefusesTheNewTopic() {
        when(topics.findByParentTopicId(parent)).thenReturn(List.of(topic(parent, 3)));

        assertThrows(TopicSortOrderTakenException.class,
                () -> TopicSortOrders.requireFree(topics, parent, null, 3, null));
    }

    @Test
    void sameOrderUnderAnotherParentIsAllowed() {
        when(topics.findByParentTopicId(parent)).thenReturn(List.of());
        when(topics.findByParentTopicId(UUID.randomUUID())).thenReturn(List.of(topic(UUID.randomUUID(), 3)));

        assertDoesNotThrow(() -> TopicSortOrders.requireFree(topics, parent, null, 3, null));
    }

    @Test
    void topicMayKeepItsOwnOrderWhenItIsTheOnlyHolder() {
        var self = topic(parent, 3);
        when(topics.findByParentTopicId(parent)).thenReturn(List.of(self));

        assertDoesNotThrow(() -> TopicSortOrders.requireFree(topics, parent, null, 3, self.getId()));
    }

    @Test
    void rootTopicsOfOneCourseShareOneGroup() {
        UUID course = UUID.randomUUID();
        var root = topic(null, 1);
        root.assignCourse(course);
        when(topics.findRootTopics()).thenReturn(List.of(root));

        assertThrows(TopicSortOrderTakenException.class, () -> TopicSortOrders.requireFree(topics, null, course, 1, null));
        assertDoesNotThrow(() -> TopicSortOrders.requireFree(topics, null, UUID.randomUUID(), 1, null));
        assertDoesNotThrow(() -> TopicSortOrders.requireFree(topics, null, null, 1, null));
    }

    private static com.ieltspath.content.domain.aggregate.Topic topic(UUID parentId, int sortOrder) {
        return com.ieltspath.content.domain.aggregate.Topic.create(parentId, "T-" + UUID.randomUUID(), "Topic", sortOrder, null, null);
    }
}
