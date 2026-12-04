package com.ieltspath.content.infrastructure.persistence.adapter;

import com.ieltspath.content.domain.aggregate.Question;
import com.ieltspath.content.domain.entity.QuestionVersion;
import com.ieltspath.content.domain.repository.QuestionRepository;
import com.ieltspath.content.domain.vo.QuestionDifficulty;
import com.ieltspath.content.infrastructure.persistence.mapper.QuestionPersistenceMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.jackson.JacksonAutoConfiguration;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/** A question read straight after a version was added in the same transaction already contains that version. */
@DataJpaTest(properties = {"spring.cloud.config.enabled=false", "spring.jpa.hibernate.ddl-auto=none"})
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Import({QuestionRepositoryAdapter.class, LessonAuthoringRepositoryAdapter.class, QuestionPersistenceMapper.class, JacksonAutoConfiguration.class})
@Testcontainers(disabledWithoutDocker = true)
class QuestionRepositoryPendingWritesTest {

    @Container
    private static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:15-alpine");

    @DynamicPropertySource
    static void postgres(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        registry.add("spring.datasource.username", POSTGRES::getUsername);
        registry.add("spring.datasource.password", POSTGRES::getPassword);
        registry.add("spring.datasource.driver-class-name", () -> "org.postgresql.Driver");
    }

    @Autowired JdbcTemplate jdbc;
    @Autowired QuestionRepository questions;

    @Test
    void findingAfterPendingWritesReturnsTheVersionAddedInTheSameTransaction() {
        UUID id = UUID.randomUUID();
        jdbc.update("INSERT INTO questions(id,code,question_type,skill,purpose,status) "
                + "VALUES(?,'Q-' || replace(?::text,'-',''),'MULTIPLE_CHOICE','READING','LEARNING','DRAFT')", id, id);
        Question loaded = questions.findById(id).orElseThrow();
        loaded.addVersion(QuestionVersion.create(loaded.getId(), 1, "Which one?", List.of(), "{}", "Because.",
                QuestionDifficulty.MEDIUM));
        questions.save(loaded);

        Question found = questions.findByIdAfterPendingWrites(id).orElseThrow();

        assertThat(found.getVersions()).hasSize(1);
        assertThat(found.getVersions().getLast().getStem()).isEqualTo("Which one?");
    }

    @Test
    void findingAfterPendingWritesIsEmptyForAnUnknownQuestion() {
        assertThat(questions.findByIdAfterPendingWrites(UUID.randomUUID())).isEmpty();
    }
}
