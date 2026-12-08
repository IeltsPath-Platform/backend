package com.ieltspath.content.application.usecase;

import com.ieltspath.content.domain.exception.InvalidContentStateException;
import com.ieltspath.content.domain.vo.PackageType;
import com.ieltspath.content.infrastructure.persistence.adapter.JdbcExamQuarterStore;
import com.ieltspath.content.domain.vo.QuestionPurpose;
import com.ieltspath.content.domain.vo.Skill;
import com.ieltspath.content.infrastructure.persistence.adapter.JdbcLearningContentReader;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.postgresql.ds.PGSimpleDataSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** The seeded mock exams must pass the same rules an author's mock test passes to be published. */
@Testcontainers(disabledWithoutDocker = true)
class MockExamSeedTest {
    @Container private static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:15-alpine");

    @Test
    void everySeededMockExamCouldBePublished() {
        var source = new PGSimpleDataSource();
        source.setURL(POSTGRES.getJdbcUrl());
        source.setUser(POSTGRES.getUsername());
        source.setPassword(POSTGRES.getPassword());
        Flyway.configure().dataSource(source).locations("classpath:db/migration").load().migrate();
        var jdbc = new NamedParameterJdbcTemplate(source);
        var reader = new JdbcLearningContentReader(jdbc);

        var versions = jdbc.queryForList("SELECT current_published_version_id FROM content_packages "
                + "WHERE package_type = 'MOCK_TEST' ORDER BY code", Map.of(), UUID.class);

        assertThat(versions).hasSize(5);
        assertThat(reader.mockTestPackages()).extracting(exam -> exam.examQuarter())
                .containsExactly("2026-Q4", "2026-Q4", "2026-Q3", "2026-Q3", "2026-Q2");
        var quarters = new ExamQuarterUseCase(new JdbcExamQuarterStore(jdbc));
        UUID exam = reader.mockTestPackages().getFirst().packageId();
        assertThat(quarters.set(exam, "2027-Q1")).isEqualTo("2027-Q1");
        assertThat(quarters.get(exam)).isEqualTo("2027-Q1");
        assertThat(quarters.set(exam, " ")).isNull();
        assertThatThrownBy(() -> quarters.set(exam, "2027-Q5")).isInstanceOf(InvalidContentStateException.class);
        UUID practice = jdbc.queryForObject("SELECT id FROM content_packages WHERE package_type = 'PRACTICE_TEST' LIMIT 1",
                Map.of(), UUID.class);
        assertThatThrownBy(() -> quarters.set(practice, "2027-Q1")).isInstanceOf(InvalidContentStateException.class);
        for (UUID version : versions) {
            var content = reader.publishedPackageVersion(version).orElseThrow();
            assertThat(content.packageType()).isEqualTo(PackageType.MOCK_TEST);
            assertThat(MockTestPublishRules.issues(content)).isEmpty();
            assertThat(content.sections()).filteredOn(section -> section.skill() == Skill.LISTENING)
                    .flatExtracting(section -> section.items()).hasSize(40);
            assertThat(reader.questionsUsedElsewhere(version)).isEmpty();
            assertThat(reader.unpublishedQuestions(version)).isEmpty();
            assertThat(reader.questionsWithWrongPurpose(version, QuestionPurpose.EXAM)).isEmpty();
        }
    }
}
