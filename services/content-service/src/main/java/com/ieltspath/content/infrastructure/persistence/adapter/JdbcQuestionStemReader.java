package com.ieltspath.content.infrastructure.persistence.adapter;

import com.ieltspath.content.application.port.BankQuestion;
import com.ieltspath.content.application.port.QuestionStemReader;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.UUID;

@Component
public class JdbcQuestionStemReader implements QuestionStemReader {

    private final JdbcTemplate jdbc;

    public JdbcQuestionStemReader(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public List<String> stemsOf(UUID knowledgePointId) {
        return jdbc.queryForList("""
                SELECT v.stem
                FROM question_knowledge_points link
                JOIN question_versions v ON v.id = link.question_version_id
                WHERE link.knowledge_point_id = ? AND v.stem IS NOT NULL
                GROUP BY v.stem
                ORDER BY MAX(v.created_at) DESC, v.stem
                """, String.class, knowledgePointId);
    }

    @Override
    public List<BankQuestion> questionsOf(Collection<UUID> knowledgePointIds) {
        if (knowledgePointIds.isEmpty()) return List.of();
        String marks = String.join(",", Collections.nCopies(knowledgePointIds.size(), "?"));
        return jdbc.query("""
                SELECT link.knowledge_point_id, v.stem, v.options, v.answer_spec
                FROM question_knowledge_points link
                JOIN question_versions v ON v.id = link.question_version_id
                WHERE link.knowledge_point_id IN (%s) AND v.stem IS NOT NULL
                ORDER BY v.created_at DESC, v.stem
                """.formatted(marks), (row, number) -> new BankQuestion(row.getObject(1, UUID.class), row.getString(2),
                row.getString(3), row.getString(4)), knowledgePointIds.toArray());
    }
}
