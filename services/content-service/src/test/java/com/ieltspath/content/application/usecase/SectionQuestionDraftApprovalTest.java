package com.ieltspath.content.application.usecase;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.ieltspath.content.application.command.AddQuestionVersionCommand;
import com.ieltspath.content.application.command.CreateQuestionCommand;
import com.ieltspath.content.application.exception.SectionDraftException;
import com.ieltspath.content.application.port.SectionKnowledgePointReader;
import com.ieltspath.content.application.port.LearningContentReader;
import com.ieltspath.content.application.result.AuthorSectionQuestionResult;
import com.ieltspath.content.application.result.PackageVersionContentResult;
import com.ieltspath.content.application.result.QuestionResult;
import com.ieltspath.content.application.result.SectionQuestionRules;
import com.ieltspath.content.domain.aggregate.AiDraft;
import com.ieltspath.content.domain.aggregate.ContentPackage;
import com.ieltspath.content.domain.aggregate.Question;
import com.ieltspath.content.domain.entity.ContentPackageVersion;
import com.ieltspath.content.domain.entity.ContentSection;
import com.ieltspath.content.domain.entity.QuestionVersion;
import com.ieltspath.content.domain.repository.AiDraftRepository;
import com.ieltspath.content.domain.repository.ContentPackageRepository;
import com.ieltspath.content.domain.repository.QuestionRepository;
import com.ieltspath.content.domain.vo.DraftKind;
import com.ieltspath.content.domain.vo.DraftStatus;
import com.ieltspath.content.domain.vo.PackageType;
import com.ieltspath.content.domain.vo.PlacementPool;
import com.ieltspath.content.domain.vo.PublicationStatus;
import com.ieltspath.content.domain.vo.QuestionDifficulty;
import com.ieltspath.content.domain.vo.QuestionPurpose;
import com.ieltspath.content.domain.vo.QuestionType;
import com.ieltspath.content.domain.vo.Skill;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.ArgumentCaptor;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.HexFormat;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.never;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Approving a section draft creates questions whose purpose is the one that publishing the test will ask for, and links
 * each to the knowledge point the author confirmed, if any.
 */
class SectionQuestionDraftApprovalTest {
    private static final String SOURCE = "The community garden opens every day from nine until five and has a small cafe by the gate.";

    private final ObjectMapper json = new ObjectMapper();
    private final UUID author = UUID.randomUUID();
    private final UUID draftId = UUID.randomUUID();
    private final UUID itemId = UUID.randomUUID();
    private final AiDraftRepository drafts = mock(AiDraftRepository.class);
    private final ContentPackageRepository packages = mock(ContentPackageRepository.class);
    private final LearningContentReader content = mock(LearningContentReader.class);
    private final CreateQuestionUseCase createQuestion = mock(CreateQuestionUseCase.class);
    private final AddQuestionVersionUseCase addVersion = mock(AddQuestionVersionUseCase.class);
    private final AddSectionQuestionUseCase addToSection = mock(AddSectionQuestionUseCase.class);
    private final QuestionRepository questions = mock(QuestionRepository.class);
    private final SectionKnowledgePointReader points = mock(SectionKnowledgePointReader.class);
    private final com.ieltspath.content.application.port.QuestionStemReader stems =
            mock(com.ieltspath.content.application.port.QuestionStemReader.class);
    private UUID itemPoint;
    private final SectionQuestionDraftReviewUseCase useCase = new SectionQuestionDraftReviewUseCase(
            drafts, packages, content, createQuestion, addVersion, addToSection, questions, json,
            new SectionQuestionRules(80, 20_000, 10, .8, .5, 4, 12, 400, 20),
            Clock.fixed(Instant.parse("2026-12-11T00:00:00Z"), ZoneOffset.UTC), points,
            stems);

    // The last column is the purpose an older draft stored in its request; it must not decide anything any more.
    @ParameterizedTest
    @CsvSource({
            "MOCK_TEST,EXAM,EXAM", "PLACEMENT_TEST,PLACEMENT,PLACEMENT", "PRACTICE_SET,LEARNING,PRACTICE",
            "TOPIC_TEST,LEARNING,TOPIC_TEST", "COURSE_TEST,LEARNING,COURSE_TEST", "TOPIC_TEST,LEARNING,EXAM"
    })
    void createsTheApprovedQuestionWithThePurposeOfTheTestKind(PackageType type, QuestionPurpose expected,
                                                                String storedPurpose) throws Exception {
        approveOne(type, expected, storedPurpose);

        ArgumentCaptor<CreateQuestionCommand> command = ArgumentCaptor.forClass(CreateQuestionCommand.class);
        verify(createQuestion).execute(command.capture());
        assertThat(command.getValue().purpose()).isEqualTo(expected);
    }

    @Test
    void linksTheQuestionToThePointTheAuthorConfirmed() throws Exception {
        UUID point = UUID.randomUUID();
        itemPoint = point;
        when(points.eligible(any(), any())).thenReturn(List.of(new SectionKnowledgePointReader.Point(point, "R_SKIM", "Skimming", null)));

        approveOne(PackageType.TOPIC_TEST, QuestionPurpose.LEARNING, "TOPIC_TEST");

        ArgumentCaptor<AddQuestionVersionCommand> version = ArgumentCaptor.forClass(AddQuestionVersionCommand.class);
        verify(addVersion).execute(version.capture());
        assertThat(version.getValue().knowledgePoints()).singleElement().satisfies(input -> {
            assertThat(input.knowledgePointId()).isEqualTo(point);
            assertThat(input.weight()).isEqualByComparingTo("1");
        });
    }

    @Test
    void leavesTheQuestionWithoutAPointWhenTheAuthorKeptNone() throws Exception {
        itemPoint = null;

        approveOne(PackageType.TOPIC_TEST, QuestionPurpose.LEARNING, "TOPIC_TEST");

        ArgumentCaptor<AddQuestionVersionCommand> version = ArgumentCaptor.forClass(AddQuestionVersionCommand.class);
        verify(addVersion).execute(version.capture());
        assertThat(version.getValue().knowledgePoints()).isNull();
    }

    @Test
    @SuppressWarnings("unchecked")
    void aPointThatIsNoLongerOfferedStopsTheApprovalBeforeAnyQuestionIsMade() {
        itemPoint = UUID.randomUUID();
        when(points.eligible(any(), any())).thenReturn(List.of());

        assertThatThrownBy(() -> approveOne(PackageType.TOPIC_TEST, QuestionPurpose.LEARNING, "TOPIC_TEST"))
                .isInstanceOfSatisfying(SectionDraftException.class, failure -> {
                    assertThat(failure.code()).isEqualTo("INVALID_DRAFT_ITEM");
                    var items = (List<java.util.Map<String, Object>>) failure.details().get("items");
                    assertThat(items.get(0).get("reason")).isEqualTo("KNOWLEDGE_POINT_UNAVAILABLE");
                });
        verify(createQuestion, never()).execute(any());
    }

    @Test
    @SuppressWarnings("unchecked")
    void aQuestionTheBankOfItsPointAlreadyAsksStopsTheApproval() {
        UUID point = UUID.randomUUID();
        itemPoint = point;
        when(points.eligible(any(), any())).thenReturn(List.of(new SectionKnowledgePointReader.Point(point, "R_SKIM", "Skimming", null)));
        when(stems.questionsOf(any())).thenReturn(List.of(new com.ieltspath.content.application.port.BankQuestion(point,
                "Which service is by the gate?", "[{\"optionKey\":\"B\",\"content\":\"A small cafe\"}]", "{\"correct\":\"B\"}")));

        assertThatThrownBy(() -> approveOne(PackageType.TOPIC_TEST, QuestionPurpose.LEARNING, "TOPIC_TEST"))
                .isInstanceOfSatisfying(SectionDraftException.class, failure -> {
                    var items = (List<java.util.Map<String, Object>>) failure.details().get("items");
                    assertThat(items.get(0).get("reason")).isEqualTo("DUPLICATE_STEM");
                });
        verify(createQuestion, never()).execute(any());
    }

    private void approveOne(PackageType type, QuestionPurpose expected, String storedPurpose) throws Exception {
        ContentPackage pkg = packageOf(type);
        ContentPackageVersion version = pkg.createDraftVersion("{}");
        ContentSection section = ContentSection.create(version.getId(), "Reading", Skill.READING, 1, null, "Directions");
        version.addSection(section);
        stubDraft(pkg, version, section, storedPurpose);
        Question created = Question.create(QuestionType.MULTIPLE_CHOICE, Skill.READING, null, expected);
        created.addVersion(QuestionVersion.create(created.getId(), 1, "Which service is by the gate?", List.of(),
                "{}", "The source mentions it.", QuestionDifficulty.MEDIUM));
        when(createQuestion.execute(any())).thenReturn(new QuestionResult(created.getId(), QuestionType.MULTIPLE_CHOICE,
                Skill.READING, null, PublicationStatus.DRAFT, null, Instant.now(), Instant.now()));
        when(questions.findByIdAfterPendingWrites(created.getId())).thenReturn(Optional.of(created));
        when(addToSection.execute(any(), any(), any(), any(), any())).thenReturn(new AuthorSectionQuestionResult(
                UUID.randomUUID(), created.getVersions().getLast().getId(), 1, BigDecimal.ONE));

        useCase.approve(author, draftId, List.of(itemId), 1, false);
    }

    private static ContentPackage packageOf(PackageType type) {
        return switch (type) {
            case PLACEMENT_TEST -> ContentPackage.create("PKG", "Package", type, null, null, null, PlacementPool.BAND_5_9);
            case TOPIC_TEST -> ContentPackage.createFinalTest("PKG", "Package", type, null, UUID.randomUUID(), null);
            case COURSE_TEST -> ContentPackage.createFinalTest("PKG", "Package", type, null, null, UUID.randomUUID());
            default -> ContentPackage.create("PKG", "Package", type, null);
        };
    }

    private void stubDraft(ContentPackage pkg, ContentPackageVersion version, ContentSection section, String storedPurpose)
            throws Exception {
        var source = new RequestSectionQuestionDraftUseCase.Source("PASSAGE", SOURCE, sha256(SOURCE));
        ObjectNode stored = json.valueToTree(new RequestSectionQuestionDraftUseCase.StoredRequest(pkg.getId(),
                version.getId(), section.getId(), QuestionType.MULTIPLE_CHOICE, 1, null, Skill.READING, null, source));
        String request = json.writeValueAsString(stored.put("purpose", storedPurpose));
        ObjectNode result = json.createObjectNode().put("revision", 1);
        ObjectNode item = result.putArray("items").addObject().put("itemId", itemId.toString())
                .put("stem", "Which service is by the gate?").put("explanation", "The source mentions a small cafe.");
        item.putArray("options").addObject().put("optionKey", "A").put("content", "A small cafe").put("sortOrder", 1);
        item.withArray("options").addObject().put("optionKey", "B").put("content", "A car park").put("sortOrder", 2);
        item.putObject("answerSpec").put("type", "CHOICE").put("correct", "A");
        if (itemPoint != null) item.put("knowledgePointId", itemPoint.toString());
        AiDraft draft = new AiDraft(draftId, DraftKind.SECTION_QUESTIONS, DraftStatus.READY, author, request,
                json.writeValueAsString(result), null, null, null, Instant.now(), null, Instant.now(), null, null, null);
        when(drafts.findById(draftId)).thenReturn(Optional.of(draft));
        when(drafts.findByIdForUpdate(draftId)).thenReturn(Optional.of(draft));
        when(packages.findByIdForUpdate(pkg.getId())).thenReturn(Optional.of(pkg));
        when(content.packageVersionContent(version.getId())).thenReturn(Optional.of(new PackageVersionContentResult(
                version.getId(), pkg.getId(), pkg.getPackageType(), null, "{}", List.of(
                new PackageVersionContentResult.Section(section.getId(), section.getTitle(), Skill.READING, null, 1, 1,
                        null, SOURCE, null, List.of(), List.of())))));
    }

    private static String sha256(String value) throws Exception {
        return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8)));
    }
}
