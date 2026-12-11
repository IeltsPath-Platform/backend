package com.ieltspath.content.domain.repository;

import com.ieltspath.content.domain.aggregate.Topic;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface TopicRepository {
    Topic save(Topic topic);
    Optional<Topic> findById(UUID id);
    Optional<Topic> findByCode(String code);
    List<Topic> findAll();
    List<Topic> findAllVisibleToLearners();
    Optional<Topic> findVisibleToLearnersById(UUID id);

    List<Topic> findAllByIds(Collection<UUID> ids);
    List<Topic> findRootTopics();
    List<Topic> findByParentTopicId(UUID parentTopicId);
    boolean existsByCode(String code);
    boolean hasPublishedLessons(UUID topicId);
}

