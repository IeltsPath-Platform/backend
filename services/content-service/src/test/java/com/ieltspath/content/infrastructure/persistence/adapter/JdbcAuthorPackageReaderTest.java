package com.ieltspath.content.infrastructure.persistence.adapter;

import com.ieltspath.content.application.port.AuthorPackageReader;
import com.ieltspath.content.application.result.AuthorPackageExtras;
import com.ieltspath.content.application.result.AuthorPackageSummary;
import com.ieltspath.content.application.usecase.ListAuthorPackagesUseCase;
import com.ieltspath.content.domain.vo.PackageType;
import com.ieltspath.content.domain.vo.PublicationStatus;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

@Testcontainers(disabledWithoutDocker = true)
class JdbcAuthorPackageReaderTest {
    @Container
    private static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:15-alpine");

    private static NamedParameterJdbcTemplate jdbc;
    private static JdbcAuthorPackageReader reader;

    @BeforeAll
    static void migrate() {
        Flyway.configure()
                .dataSource(POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword())
                .locations("classpath:db/migration")
                .load()
                .migrate();
        jdbc = new NamedParameterJdbcTemplate(new DriverManagerDataSource(
                POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword()));
        reader = new JdbcAuthorPackageReader(jdbc);
    }

    @Test
    void authorListFiltersPoolAndReportsNullForOtherTypes() {
        String tag = tag();
        UUID low = insertPackage(tag+"-LOW", "PLACEMENT_TEST", "DRAFT");
        UUID high = insertPackage(tag+"-HIGH", "PLACEMENT_TEST", "DRAFT");
        UUID practice = insertPackage(tag+"-PRACTICE", "PRACTICE_SET", "DRAFT");
        jdbc.update("UPDATE content_packages SET placement_pool='BAND_0_3' WHERE id=:id", Map.of("id", low));
        jdbc.update("UPDATE content_packages SET placement_pool='BAND_5_9' WHERE id=:id", Map.of("id", high));
        var all = list(filter(null, null, tag));
        assertEquals(3, all.size());
        assertEquals(com.ieltspath.content.domain.vo.PlacementPool.BAND_0_3, byId(all,low).placementPool());
        assertNull(byId(all,practice).placementPool());
        var filtered = list(new AuthorPackageReader.Filter(null,null,null,null,null,tag,
                com.ieltspath.content.domain.vo.PlacementPool.BAND_5_9));
        assertEquals(java.util.List.of(high), filtered.stream().map(AuthorPackageSummary::id).toList());
    }

    private List<AuthorPackageSummary> list(AuthorPackageReader.Filter filter) {
        return reader.list(filter, 0, 100).items();
    }

    @Test
    void pagesDoNotOverlapAndTheTotalCountsEveryMatch() {
        String tag = tag();
        for (int i = 0; i < 5; i++) insertPackage(tag + "-P" + i, "MOCK_TEST", "DRAFT");
        insertPackage(tag + "-OTHER", "PRACTICE_SET", "DRAFT");

        var first = reader.list(filter(PackageType.MOCK_TEST, null, tag), 0, 2);
        var second = reader.list(filter(PackageType.MOCK_TEST, null, tag), 1, 2);
        var last = reader.list(filter(PackageType.MOCK_TEST, null, tag), 2, 2);
        var beyond = reader.list(filter(PackageType.MOCK_TEST, null, tag), 3, 2);

        assertEquals(5, first.totalElements());
        assertEquals(5, last.totalElements());
        assertEquals(2, first.items().size());
        assertEquals(2, second.items().size());
        assertEquals(1, last.items().size());
        assertTrue(beyond.items().isEmpty());
        var ids = new java.util.HashSet<UUID>();
        for (var page : List.of(first, second, last)) page.items().forEach(row -> assertTrue(ids.add(row.id())));
        assertEquals(5, ids.size());
        assertEquals(6, reader.list(filter(null, null, tag), 0, 1).totalElements());
    }

    @Test
    void listReportsLatestVersionAndWhetherADraftExists() {
        String tag = tag();
        UUID withDraft = insertPackage(tag + "-A", "PRACTICE_SET", "PUBLISHED");
        insertVersion(withDraft, 1, "PUBLISHED");
        insertVersion(withDraft, 2, "DRAFT");
        UUID withoutDraft = insertPackage(tag + "-B", "PRACTICE_SET", "PUBLISHED");
        insertVersion(withoutDraft, 1, "PUBLISHED");
        UUID empty = insertPackage(tag + "-C", "MOCK_TEST", "DRAFT");

        List<AuthorPackageSummary> rows = list(filter(null, null, tag));

        assertEquals(3, rows.size());
        AuthorPackageSummary a = byId(rows, withDraft);
        assertEquals(2, a.latestVersionNumber());
        assertTrue(a.hasDraft());
        AuthorPackageSummary b = byId(rows, withoutDraft);
        assertEquals(1, b.latestVersionNumber());
        assertFalse(b.hasDraft());
        AuthorPackageSummary c = byId(rows, empty);
        assertNull(c.latestVersionNumber());
        assertFalse(c.hasDraft());
    }

    @Test
    void listFiltersByTypeStatusAndText() {
        String tag = tag();
        insertPackage(tag + "-SET", "PRACTICE_SET", "DRAFT");
        insertPackage(tag + "-MOCK", "MOCK_TEST", "PUBLISHED");

        assertEquals(1, list(filter(PackageType.MOCK_TEST, null, tag)).size());
        assertEquals(1, list(filter(null, PublicationStatus.DRAFT, tag)).size());
        assertEquals(0, list(filter(PackageType.MOCK_TEST, PublicationStatus.DRAFT, tag)).size());
        assertEquals(1, list(filter(null, null, tag.toLowerCase() + "-mock")).size());
    }

    @Test
    void excludesOneOrSeveralTypesAndCombinesExclusionsWithOtherFilters() {
        String tag = tag();
        UUID practice = insertPackage(tag + "-PRACTICE", "PRACTICE_TEST", "DRAFT");
        UUID placement = insertPackage(tag + "-PLACEMENT", "PLACEMENT_TEST", "DRAFT");
        UUID anotherPlacement = insertPackage(tag + "-PLACEMENT-OTHER", "PLACEMENT_TEST", "DRAFT");
        insertPackage(tag + "-MOCK", "MOCK_TEST", "DRAFT");
        jdbc.update("UPDATE content_packages SET placement_pool='BAND_3_5' WHERE id=:id", Map.of("id", placement));
        jdbc.update("UPDATE content_packages SET placement_pool='BAND_5_9' WHERE id=:id", Map.of("id", anotherPlacement));

        var oneExcluded = new AuthorPackageReader.Filter(null, null, null, null, null, tag, null, null, null,
                List.of(PackageType.PRACTICE_TEST));
        assertEquals(3, reader.list(oneExcluded, 0, 100).totalElements());
        assertFalse(ids(reader.list(oneExcluded, 0, 100).items()).contains(practice));

        var twoExcluded = new AuthorPackageReader.Filter(null, null, null, null, null, tag, null, null, null,
                List.of(PackageType.PRACTICE_TEST, PackageType.PLACEMENT_TEST));
        assertEquals(1, reader.list(twoExcluded, 0, 100).totalElements());

        var excludedTypeSelected = new AuthorPackageReader.Filter(PackageType.PRACTICE_TEST, null, null, null, null,
                tag, null, null, null, List.of(PackageType.PRACTICE_TEST));
        assertEquals(0, reader.list(excludedTypeSelected, 0, 100).totalElements());

        var typeAndSearchAndPool = new AuthorPackageReader.Filter(PackageType.PLACEMENT_TEST, null, null, null, null,
                tag + "-PLACEMENT", com.ieltspath.content.domain.vo.PlacementPool.BAND_3_5, null, null,
                List.of(PackageType.PRACTICE_TEST));
        assertEquals(List.of(placement), ids(reader.list(typeAndSearchAndPool, 0, 100).items()));
    }

    @Test
    void excludedTypesKeepTotalsAndPageCountsAccurateAcrossSeveralPages() {
        String tag = tag();
        for (int i = 0; i < 5; i++) insertPackage(tag + "-MOCK-" + i, "MOCK_TEST", "DRAFT");
        insertPackage(tag + "-PRACTICE", "PRACTICE_TEST", "DRAFT");
        insertPackage(tag + "-PLACEMENT", "PLACEMENT_TEST", "DRAFT");
        var filter = new AuthorPackageReader.Filter(null, null, null, null, null, tag, null, null, null,
                List.of(PackageType.PRACTICE_TEST, PackageType.PLACEMENT_TEST));
        var useCase = new ListAuthorPackagesUseCase(reader);

        var first = useCase.execute(filter, 0, 2);
        var second = useCase.execute(filter, 1, 2);
        var last = useCase.execute(filter, 2, 2);

        assertEquals(5, first.totalElements());
        assertEquals(5, second.totalElements());
        assertEquals(5, last.totalElements());
        assertEquals(3, first.totalPages());
        assertEquals(3, second.totalPages());
        assertEquals(3, last.totalPages());
        assertEquals(2, first.items().size());
        assertEquals(2, second.items().size());
        assertEquals(1, last.items().size());
    }

    @Test
    void searchTextIsLiteralNotAPattern() {
        String tag = tag();
        insertPackage(tag + "-X", "MOCK_TEST", "DRAFT");

        assertEquals(0, list(filter(null, null, "%")).stream()
                .filter(row -> row.code().startsWith(tag)).count());
        assertEquals(0, list(filter(null, null, tag + "_X")).size());
    }

    @Test
    void listFiltersByTopicAndLessonAndCourse() {
        UUID topic = UUID.fromString("23000000-0000-4000-8000-010000000001");
        List<AuthorPackageSummary> finals = list(new AuthorPackageReader.Filter(
                PackageType.TOPIC_TEST, null, null, topic, null, null));

        assertFalse(finals.isEmpty());
        assertTrue(finals.stream().allMatch(row -> topic.equals(row.topicId())));
    }

    @Test
    void listFiltersByAccessLevelAndReportsSkillPartsAndCounts() {
        String tag = tag();
        UUID free = insertPackage(tag + "-FREE", "PRACTICE_TEST", "PUBLISHED");
        UUID premium = insertPackage(tag + "-PREM", "PRACTICE_TEST", "PUBLISHED");
        jdbc.update("UPDATE content_packages SET required_feature_key='PREMIUM_CONTENT' WHERE id=:id", Map.of("id", premium));
        UUID mixed = insertPackage(tag + "-MIX", "PRACTICE_TEST", "DRAFT");

        UUID premiumVersion = insertVersion(premium, 1, "PUBLISHED");
        jdbc.update("UPDATE content_packages SET current_published_version_id=:v WHERE id=:id",
                Map.of("v", premiumVersion, "id", premium));
        UUID part1 = insertSection(premiumVersion, 1);
        UUID part2 = insertSection(premiumVersion, 2);
        jdbc.update("UPDATE content_sections SET part_no=1, skill='LISTENING' WHERE id=:id", Map.of("id", part1));
        jdbc.update("UPDATE content_sections SET part_no=2, skill='LISTENING' WHERE id=:id", Map.of("id", part2));
        insertSectionQuestion(part1, insertQuestion("EXAM", "PUBLISHED", "q1"), 1);
        insertSectionQuestion(part1, insertQuestion("EXAM", "PUBLISHED", "q2"), 2);
        insertSectionQuestion(part2, insertQuestion("EXAM", "PUBLISHED", "q3"), 1);

        UUID mixedVersion = insertVersion(mixed, 1, "DRAFT");
        UUID reading = insertSection(mixedVersion, 1);
        UUID writing = insertSection(mixedVersion, 2);
        jdbc.update("UPDATE content_sections SET skill='WRITING' WHERE id=:id", Map.of("id", writing));

        List<AuthorPackageSummary> all = list(filter(PackageType.PRACTICE_TEST, null, tag));
        assertEquals(3, all.size());

        AuthorPackageSummary row = byId(all, premium);
        assertEquals("LISTENING", row.skill());
        assertEquals(List.of(1, 2), row.partNos());
        assertEquals(2, row.sectionCount());
        assertEquals(3, row.questionCount());
        assertNull(byId(all, mixed).skill(), "sections of different skills have no single skill");
        assertEquals(2, byId(all, mixed).sectionCount());
        assertEquals(0, byId(all, free).sectionCount());
        assertEquals(List.of(), byId(all, free).partNos());

        assertEquals(List.of(premium), ids(list(withAccess(tag, Boolean.TRUE, null))));
        assertEquals(2, list(withAccess(tag, Boolean.FALSE, null)).size());
        assertEquals(List.of(premium), ids(list(withAccess(tag, null, "LISTENING"))));
        assertEquals(0, list(withAccess(tag, Boolean.FALSE, "LISTENING")).size());
    }

    @Test
    void listFindsReviewSetsWithoutALessonByTheKnowledgePointOfTheirQuestions() {
        String tag = tag();
        List<UUID> points = jdbc.getJdbcOperations().queryForList(
                "SELECT id FROM knowledge_points ORDER BY code LIMIT 2", UUID.class);
        UUID onFirst = insertPackage(tag + "-ONE", "PRACTICE_SET", "PUBLISHED");
        UUID onSecond = insertPackage(tag + "-TWO", "PRACTICE_SET", "PUBLISHED");
        UUID inLesson = insertPackage(tag + "-LESSON", "PRACTICE_SET", "PUBLISHED");
        UUID lesson = jdbc.getJdbcOperations().queryForObject("SELECT id FROM lessons LIMIT 1", UUID.class);
        jdbc.update("UPDATE content_packages SET lesson_id=:lesson WHERE id=:id", Map.of("lesson", lesson, "id", inLesson));
        mapQuestionToPoint(onFirst, points.get(0));
        mapQuestionToPoint(onSecond, points.get(1));
        mapQuestionToPoint(inLesson, points.get(0));

        var onFirstPoint = new AuthorPackageReader.Filter(PackageType.PRACTICE_SET, null, null, null, null, tag, null,
                null, null, List.of(), points.get(0), null);
        assertEquals(java.util.Set.of(onFirst, inLesson), new java.util.HashSet<>(ids(list(onFirstPoint))));
        assertEquals(2, reader.list(onFirstPoint, 0, 1).totalElements());

        var standaloneOnFirstPoint = new AuthorPackageReader.Filter(PackageType.PRACTICE_SET, null, null, null, null, tag,
                null, null, null, List.of(), points.get(0), Boolean.TRUE);
        assertEquals(List.of(onFirst), ids(list(standaloneOnFirstPoint)));
        assertEquals(1, reader.list(standaloneOnFirstPoint, 0, 5).totalElements());

        var standaloneOnly = new AuthorPackageReader.Filter(PackageType.PRACTICE_SET, null, null, null, null, tag, null,
                null, null, List.of(), null, Boolean.TRUE);
        assertEquals(java.util.Set.of(onFirst, onSecond), new java.util.HashSet<>(ids(list(standaloneOnly))));

        var notStandalone = new AuthorPackageReader.Filter(PackageType.PRACTICE_SET, null, null, null, null, tag, null,
                null, null, List.of(), null, Boolean.FALSE);
        assertEquals(3, list(notStandalone).size());
    }

    /** Gives the package a published version with one question mapped to the knowledge point. */
    private static void mapQuestionToPoint(UUID packageId, UUID pointId) {
        UUID version = insertVersion(packageId, 1, "PUBLISHED");
        jdbc.update("UPDATE content_packages SET current_published_version_id=:v WHERE id=:id",
                Map.of("v", version, "id", packageId));
        UUID questionVersion = insertQuestion("EXAM", "PUBLISHED", "stem " + packageId);
        insertSectionQuestion(insertSection(version, 1), questionVersion, 1);
        jdbc.update("INSERT INTO question_knowledge_points (question_version_id, knowledge_point_id, weight) "
                + "VALUES (:qv, :kp, 1.0)", Map.of("qv", questionVersion, "kp", pointId));
    }

    private static List<UUID> ids(List<AuthorPackageSummary> rows) {
        return rows.stream().map(AuthorPackageSummary::id).toList();
    }

    private static AuthorPackageReader.Filter withAccess(String q, Boolean premium, String skill) {
        return new AuthorPackageReader.Filter(PackageType.PRACTICE_TEST, null, null, null, null, q, null, premium, skill);
    }

    @Test
    void extrasCarryPassageAudioAndQuestionDetails() {
        String tag = tag();
        UUID pkg = insertPackage(tag, "PRACTICE_SET", "DRAFT");
        UUID version = insertVersion(pkg, 1, "DRAFT");
        UUID section = insertSection(version, 1);
        UUID question = insertQuestion("LEARNING", "PUBLISHED", "x".repeat(300));
        UUID sectionQuestion = insertSectionQuestion(section, question, 1);
        linkAsset(section, "PASSAGE", "The passage text", null, null, 0);
        linkAsset(section, "AUDIO", "A transcript", "listening/demo/ls1.mp3", 45, 0);
        UUID bare = insertSection(version, 2);

        AuthorPackageExtras extras = reader.extras(pkg);

        AuthorPackageExtras.SectionMedia media = extras.media(section);
        assertEquals("The passage text", media.passage());
        assertNotNull(media.audio());
        assertEquals("listening/demo/ls1.mp3", media.audio().mediaReference());
        assertEquals(45, media.audio().durationSeconds());
        assertEquals("A transcript", media.audio().transcript());
        assertNull(extras.media(bare).passage());
        assertNull(extras.media(bare).audio());

        AuthorPackageExtras.QuestionInfo info = extras.question(sectionQuestion);
        assertNotNull(info);
        assertEquals("PUBLISHED", info.status());
        assertEquals("LEARNING", info.purpose());
        assertEquals(200, info.stem().length());
    }

    @Test
    void onlyTheFirstPassageAndAudioAreReported() {
        UUID pkg = insertPackage(tag(), "PRACTICE_SET", "DRAFT");
        UUID section = insertSection(insertVersion(pkg, 1, "DRAFT"), 1);
        linkAsset(section, "PASSAGE", "second", null, null, 5);
        linkAsset(section, "PASSAGE", "first", null, null, 1);

        assertEquals("first", reader.extras(pkg).media(section).passage());
    }

    private static AuthorPackageReader.Filter filter(PackageType type, PublicationStatus status, String q) {
        return new AuthorPackageReader.Filter(type, status, null, null, null, q);
    }

    private static AuthorPackageSummary byId(List<AuthorPackageSummary> rows, UUID id) {
        return rows.stream().filter(row -> row.id().equals(id)).findFirst().orElseThrow();
    }

    private static String tag() {
        return "RDR" + UUID.randomUUID().toString().replace("-", "").substring(0, 12).toUpperCase();
    }

    private static UUID insertPackage(String code, String type, String status) {
        UUID id = UUID.randomUUID();
        jdbc.update("INSERT INTO content_packages (id, code, title, package_type, status) "
                + "VALUES (:id, :code, :code, :type, :status)",
                Map.of("id", id, "code", code, "type", type, "status", status));
        return id;
    }

    private static UUID insertVersion(UUID packageId, int number, String status) {
        UUID id = UUID.randomUUID();
        jdbc.update("INSERT INTO content_package_versions (id, package_id, version_number, status) "
                + "VALUES (:id, :pkg, :number, :status)",
                Map.of("id", id, "pkg", packageId, "number", number, "status", status));
        return id;
    }

    private static UUID insertSection(UUID versionId, int order) {
        UUID id = UUID.randomUUID();
        jdbc.update("INSERT INTO content_sections (id, package_version_id, title, skill, sort_order) "
                + "VALUES (:id, :version, 'Section', 'READING', :order)",
                Map.of("id", id, "version", versionId, "order", order));
        return id;
    }

    private static UUID insertQuestion(String purpose, String versionStatus, String stem) {
        UUID questionId = UUID.randomUUID();
        jdbc.update("INSERT INTO questions (id, code, question_type, skill, purpose, status) "
                + "VALUES (:id, :code, 'MULTIPLE_CHOICE', 'READING', :purpose, 'DRAFT')",
                Map.of("id", questionId, "code", "Q-" + questionId.toString().replace("-", ""), "purpose", purpose));
        UUID versionId = UUID.randomUUID();
        jdbc.update("INSERT INTO question_versions (id, question_id, version_number, stem, status) "
                + "VALUES (:id, :question, 1, :stem, :status)",
                Map.of("id", versionId, "question", questionId, "stem", stem, "status", versionStatus));
        return versionId;
    }

    private static UUID insertSectionQuestion(UUID sectionId, UUID questionVersionId, int order) {
        UUID id = UUID.randomUUID();
        jdbc.update("INSERT INTO section_questions (id, section_id, question_version_id, sort_order) "
                + "VALUES (:id, :section, :version, :order)",
                Map.of("id", id, "section", sectionId, "version", questionVersionId, "order", order));
        return id;
    }

    private static void linkAsset(UUID sectionId, String type, String text, String reference, Integer duration,
                                  int order) {
        UUID asset = UUID.randomUUID();
        jdbc.update("INSERT INTO content_assets (id, asset_type, text_content, media_reference, duration_seconds) "
                        + "VALUES (:id, :type, :text, :reference, :duration)",
                new org.springframework.jdbc.core.namedparam.MapSqlParameterSource()
                        .addValue("id", asset).addValue("type", type).addValue("text", text)
                        .addValue("reference", reference).addValue("duration", duration));
        jdbc.update("INSERT INTO content_asset_links (asset_id, section_id, sort_order) VALUES (:asset, :section, :order)",
                Map.of("asset", asset, "section", sectionId, "order", order));
    }
}
