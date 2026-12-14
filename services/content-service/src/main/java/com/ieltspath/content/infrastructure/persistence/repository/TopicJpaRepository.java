package com.ieltspath.content.infrastructure.persistence.repository;

import com.ieltspath.content.infrastructure.persistence.entity.TopicJpaEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface TopicJpaRepository extends JpaRepository<TopicJpaEntity, UUID> {
    String VISIBLE_TOPICS = """
            WITH RECURSIVE visible_topics AS (
                SELECT t.* FROM topics t
                LEFT JOIN courses c ON c.id = t.course_id
                WHERE t.parent_topic_id IS NULL AND t.status = 'ACTIVE'
                  AND (t.course_id IS NULL OR c.status = 'ACTIVE')
                UNION ALL
                SELECT t.* FROM topics t
                JOIN visible_topics parent ON parent.id = t.parent_topic_id
                LEFT JOIN courses c ON c.id = t.course_id
                WHERE t.status = 'ACTIVE' AND (t.course_id IS NULL OR c.status = 'ACTIVE')
            )
            """;

    @Query(value = VISIBLE_TOPICS + "SELECT * FROM visible_topics ORDER BY sort_order, id", nativeQuery = true)
    List<TopicJpaEntity> findAllVisibleToLearners();

    @Query(value = VISIBLE_TOPICS + "SELECT * FROM visible_topics WHERE id = :id", nativeQuery = true)
    Optional<TopicJpaEntity> findVisibleToLearnersById(@Param("id") UUID id);

    Optional<TopicJpaEntity> findByCode(String code);
    List<TopicJpaEntity> findByParentTopicIdIsNullOrderBySortOrderAsc();
    List<TopicJpaEntity> findByParentTopicIdOrderBySortOrderAsc(UUID parentTopicId);
    boolean existsByCode(String code);

    @Query(value = "SELECT EXISTS (SELECT 1 FROM lessons WHERE topic_id = :topicId AND status = 'PUBLISHED')",
            nativeQuery = true)
    boolean hasPublishedLessons(@Param("topicId") UUID topicId);
}

