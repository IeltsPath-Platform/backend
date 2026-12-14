package com.ieltspath.content.application.usecase;

import com.ieltspath.content.application.command.PublishContentPackageCommand;
import com.ieltspath.content.application.port.LearningContentReader;
import com.ieltspath.content.application.result.ContentPackageResult;
import com.ieltspath.content.application.result.PackageQuestionSpec;
import com.ieltspath.content.application.result.PackageVersionContentResult;
import com.ieltspath.content.domain.vo.AccessTier;
import com.ieltspath.content.domain.aggregate.ContentPackage;
import com.ieltspath.content.domain.entity.ContentPackageVersion;
import com.ieltspath.content.domain.exception.ContentPackageNotFoundException;
import com.ieltspath.content.domain.exception.InvalidContentStateException;
import com.ieltspath.content.domain.exception.InvalidPackageLessonException;
import com.ieltspath.content.domain.exception.QuestionAlreadyUsedException;
import com.ieltspath.content.domain.exception.QuestionPurposeMismatchException;
import com.ieltspath.content.domain.exception.QuestionNotPublishedException;
import com.ieltspath.content.domain.exception.PackagePublishBlockedException;
import com.ieltspath.content.domain.vo.SkillMismatch;
import com.ieltspath.content.domain.repository.ContentPackageRepository;
import com.ieltspath.content.domain.vo.PackageType;
import com.ieltspath.content.domain.vo.QuestionType;
import com.ieltspath.content.domain.vo.PublicationStatus;
import com.ieltspath.content.domain.vo.QuestionUsageConflict;
import com.ieltspath.content.domain.vo.QuestionPurpose;
import com.ieltspath.content.domain.vo.UnpublishedPackageQuestion;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.InOrder;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.mockito.Mockito.inOrder;

@ExtendWith(MockitoExtension.class)
class PublishContentPackageUseCaseTest {

    @Mock
    private ContentPackageRepository contentPackageRepository;

    @Mock
    private LearningContentReader lessons;

    @InjectMocks
    private PublishContentPackageUseCase publishContentPackageUseCase;

    private ContentPackage contentPackage;
    private ContentPackageVersion version;
    private UUID packageId;
    private UUID versionId;
    private UUID userId;

    @BeforeEach
    void setUp() {
        packageId = UUID.randomUUID();
        userId = UUID.randomUUID();
        contentPackage = ContentPackage.create("PKG_01", "Practice", PackageType.PRACTICE_SET, null);
        version = ContentPackageVersion.create(contentPackage.getId(), 1, "{}");
        versionId = version.getId();
        contentPackage.addVersion(version);
    }

    /** Every refusal behind an error, whether publishing raised one or several. */
    private static List<Throwable> refusals(Throwable error) {
        return error instanceof PackagePublishBlockedException blocked
                ? List.copyOf(blocked.causes()) : List.of(error);
    }

    private void hasOneReadingQuestion(UUID versionId) {
        when(lessons.packageQuestionSpecs(versionId)).thenReturn(List.of(new PackageQuestionSpec(
                UUID.randomUUID(), QuestionType.MULTIPLE_CHOICE, com.ieltspath.content.domain.vo.Skill.READING,
                "{\"type\":\"CHOICE\",\"correct\":\"A\"}")));
    }

    @Test
    void severalProblemsAreReportedTogether() {
        UUID questionId = UUID.randomUUID();
        when(contentPackageRepository.findById(contentPackage.getId())).thenReturn(Optional.of(contentPackage));
        hasOneReadingQuestion(versionId);
        when(lessons.unpublishedQuestions(versionId)).thenReturn(List.of(
                new UnpublishedPackageQuestion(questionId, "Q-OLD", "Reading 1", "ARCHIVED")));
        when(lessons.questionsUsedElsewhere(versionId)).thenReturn(List.of(new QuestionUsageConflict(
                questionId, QuestionUsageConflict.OwnerType.PACKAGE, "PK-1", "Q-USED")));
        when(lessons.questionsWithWrongPurpose(versionId, QuestionPurpose.LEARNING)).thenReturn(List.of("Q-EXAM"));

        assertThatThrownBy(() -> publishContentPackageUseCase.execute(
                new PublishContentPackageCommand(contentPackage.getId(), versionId, userId)))
                .isInstanceOf(PackagePublishBlockedException.class)
                .hasMessageContaining("còn 3 lỗi")
                .hasMessageContaining("đã lưu trữ").hasMessageContaining("Q-OLD")
                .hasMessageContaining("Q-USED; ").hasMessageNotContaining("PK-1")
                .hasMessageNotContaining(".;")
                .hasMessageContaining("mục đích Bài học").hasMessageContaining("Q-EXAM");
        verify(contentPackageRepository, never()).save(any());
    }

    @ParameterizedTest
    @CsvSource({"PUBLIC,true", "PREMIUM,false"})
    void premiumPackagePublishesOnlyWithPrivatelyStoredAudio(AccessTier tier, boolean refused) {
        ContentPackage premium = ContentPackage.create("PKG_P", "Premium set", PackageType.PRACTICE_SET, "PREMIUM");
        ContentPackageVersion draft = ContentPackageVersion.create(premium.getId(), 1, "{}");
        premium.addVersion(draft);
        when(contentPackageRepository.findById(premium.getId())).thenReturn(Optional.of(premium));
        hasOneReadingQuestion(draft.getId());
        var audio = new PackageVersionContentResult.SectionAudio(UUID.randomUUID(), "listening/s1.mp3", null, 60,
                null, tier, null);
        when(lessons.packageVersionContent(draft.getId())).thenReturn(Optional.of(new PackageVersionContentResult(
                draft.getId(), premium.getId(), PackageType.PRACTICE_SET, null, "{}",
                List.of(new PackageVersionContentResult.Section(UUID.randomUUID(), "Part 1",
                        com.ieltspath.content.domain.vo.Skill.LISTENING, null, 1, null, audio, List.of())))));
        var command = new PublishContentPackageCommand(premium.getId(), draft.getId(), userId);

        if (refused) {
            assertThatThrownBy(() -> publishContentPackageUseCase.execute(command))
                    .isInstanceOf(InvalidContentStateException.class)
                    .hasMessageContaining("file nghe công khai ở: Part 1");
            verify(contentPackageRepository, never()).save(any());
        } else {
            when(contentPackageRepository.save(premium)).thenReturn(premium);
            publishContentPackageUseCase.execute(command);
            verify(contentPackageRepository).save(premium);
        }
    }

    @Test
    void placementWithoutPoolCannotPublish() {
        var pkg = ContentPackage.create("OLD", "Legacy placement", PackageType.PLACEMENT_TEST, null);
        var draft = ContentPackageVersion.create(pkg.getId(), 1, "{}");
        pkg.addVersion(draft);
        when(contentPackageRepository.findById(pkg.getId())).thenReturn(Optional.of(pkg));
        assertThatThrownBy(() -> publishContentPackageUseCase.execute(
                new PublishContentPackageCommand(pkg.getId(), draft.getId(), UUID.randomUUID())))
                .hasFieldOrPropertyWithValue("code", "PLACEMENT_POOL_REQUIRED");
        verify(contentPackageRepository, never()).save(any());
    }

    @Test
    @DisplayName("Should publish content package version successfully")
    void shouldPublishPackageVersionSuccessfully() {
        when(lessons.packageQuestionSpecs(versionId)).thenReturn(List.of(new PackageQuestionSpec(
                UUID.randomUUID(), QuestionType.MULTIPLE_CHOICE, com.ieltspath.content.domain.vo.Skill.READING,
                "{\"type\":\"CHOICE\",\"correct\":\"A\"}")));
        when(contentPackageRepository.findById(contentPackage.getId())).thenReturn(Optional.of(contentPackage));
        when(contentPackageRepository.save(any(ContentPackage.class))).thenAnswer(inv -> inv.getArgument(0));

        PublishContentPackageCommand command = new PublishContentPackageCommand(contentPackage.getId(), versionId, userId);
        ContentPackageResult result = publishContentPackageUseCase.execute(command);

        assertThat(result.status()).isEqualTo(PublicationStatus.PUBLISHED);
        assertThat(result.currentPublishedVersionId()).isEqualTo(versionId);
        verify(contentPackageRepository).save(contentPackage);
    }

    @Test
    @DisplayName("Should throw exception if package not found")
    void shouldThrowWhenPackageNotFound() {
        UUID nonExistent = UUID.randomUUID();
        when(contentPackageRepository.findById(nonExistent)).thenReturn(Optional.empty());

        PublishContentPackageCommand command = new PublishContentPackageCommand(nonExistent, versionId, userId);

        assertThatThrownBy(() -> publishContentPackageUseCase.execute(command))
                .isInstanceOf(ContentPackageNotFoundException.class);
    }

    @Test
    @DisplayName("Should throw exception if version does not belong to package")
    void shouldThrowWhenVersionDoesNotBelongToPackage() {
        UUID wrongVersionId = UUID.randomUUID();
        when(contentPackageRepository.findById(contentPackage.getId())).thenReturn(Optional.of(contentPackage));

        PublishContentPackageCommand command = new PublishContentPackageCommand(contentPackage.getId(), wrongVersionId, userId);

        assertThatThrownBy(() -> publishContentPackageUseCase.execute(command))
                .isInstanceOf(InvalidContentStateException.class);
    }

    @Test
    void questionsOwnedElsewherePreventPublishingWithoutChangingTheDraft() {
        UUID questionId = UUID.randomUUID();
        when(contentPackageRepository.findById(contentPackage.getId())).thenReturn(Optional.of(contentPackage));
        hasOneReadingQuestion(versionId);
        when(lessons.questionsUsedElsewhere(versionId)).thenReturn(List.of(
                new QuestionUsageConflict(questionId, QuestionUsageConflict.OwnerType.LESSON, "L1")));

        assertThatThrownBy(() -> publishContentPackageUseCase.execute(
                new PublishContentPackageCommand(contentPackage.getId(), versionId, userId)))
                .isInstanceOf(QuestionAlreadyUsedException.class)
                .hasMessageContaining("Có câu hỏi đã được dùng ở bài học hoặc gói khác")
                .satisfies(error -> assertThat(((QuestionAlreadyUsedException) error).getConflicts())
                        .containsExactly(new QuestionUsageConflict(questionId, QuestionUsageConflict.OwnerType.LESSON, "L1")));
        verify(contentPackageRepository, never()).save(any());
        assertThat(contentPackage.getStatus()).isEqualTo(PublicationStatus.DRAFT);
        assertThat(version.getStatus()).isEqualTo(PublicationStatus.DRAFT);
        assertThat(contentPackage.getCurrentPublishedVersionId()).isNull();
    }

    @ParameterizedTest
    @ValueSource(strings = {"PRACTICE_SET", "TOPIC_TEST", "COURSE_TEST", "MOCK_TEST", "PLACEMENT_TEST", "PRACTICE_TEST"})
    void everyPackageTypeRefusesUnpublishedQuestionVersions(String typeName) {
        PackageType type = PackageType.valueOf(typeName);
        ContentPackage pkg = switch (type) {
            case TOPIC_TEST -> ContentPackage.createFinalTest("UNPUBLISHED", "Draft questions", type, null,
                    UUID.randomUUID(), null);
            case COURSE_TEST -> ContentPackage.createFinalTest("UNPUBLISHED", "Draft questions", type, null,
                    null, UUID.randomUUID());
            default -> ContentPackage.create("UNPUBLISHED", "Draft questions", type, null, null, null,
                    type == PackageType.PLACEMENT_TEST ? com.ieltspath.content.domain.vo.PlacementPool.BAND_5_9 : null);
        };
        ContentPackageVersion draft = ContentPackageVersion.create(pkg.getId(), 1, "{}");
        pkg.addVersion(draft);
        UUID questionId = UUID.randomUUID();
        when(contentPackageRepository.findById(pkg.getId())).thenReturn(Optional.of(pkg));
        when(lessons.unpublishedQuestions(draft.getId())).thenReturn(List.of(
                new UnpublishedPackageQuestion(questionId, "Q-DRAFT", "Reading 1", "DRAFT")));

        assertThatThrownBy(() -> publishContentPackageUseCase.execute(
                new PublishContentPackageCommand(pkg.getId(), draft.getId(), userId)))
                .satisfies(error -> assertThat(refusals(error)).anySatisfy(refusal -> assertThat(refusal)
                        .isInstanceOf(QuestionNotPublishedException.class)
                        .hasMessage("Đề còn 1 câu hỏi chưa xuất bản. Xuất bản các câu đó trước. Câu cần xử lý: Q-DRAFT.")));
        verify(contentPackageRepository, never()).save(any());
        InOrder checks = inOrder(lessons);
        checks.verify(lessons).lockQuestionsForPublishing(draft.getId());
        checks.verify(lessons).unpublishedQuestions(draft.getId());
    }

    @Test
    void aMockTestThatIsNotAFullFourSkillExamCannotBePublished() {
        ContentPackage pkg = ContentPackage.create("MOCK-ONE", "Mock", PackageType.MOCK_TEST, null);
        ContentPackageVersion draft = ContentPackageVersion.create(pkg.getId(), 1, "{}");
        pkg.addVersion(draft);
        when(contentPackageRepository.findById(pkg.getId())).thenReturn(Optional.of(pkg));
        when(lessons.packageVersionContent(draft.getId())).thenReturn(Optional.of(
                new com.ieltspath.content.application.result.PackageVersionContentResult(draft.getId(), pkg.getId(),
                        PackageType.MOCK_TEST, null, "{}", List.of())));

        assertThatThrownBy(() -> publishContentPackageUseCase.execute(
                new PublishContentPackageCommand(pkg.getId(), draft.getId(), userId)))
                .isInstanceOf(PackagePublishBlockedException.class)
                .hasMessageContaining("thiếu phần Nghe").hasMessageContaining("thiếu phần Nói");
        verify(contentPackageRepository, never()).save(any());
        assertThat(pkg.getStatus()).isEqualTo(PublicationStatus.DRAFT);
    }

    @Test
    void aLessonsPracticeSetCannotPublishQuestionsOfAnotherSkill() {
        UUID lessonId = UUID.randomUUID();
        ContentPackage practice = ContentPackage.create("PS-NEW", "Practice", PackageType.PRACTICE_SET, null, lessonId);
        ContentPackageVersion practiceVersion = ContentPackageVersion.create(practice.getId(), 1, "{}");
        practice.addVersion(practiceVersion);
        when(contentPackageRepository.findById(practice.getId())).thenReturn(Optional.of(practice));
        when(lessons.packageVersionLeavesLessonSkills(practiceVersion.getId(), lessonId)).thenReturn(true);
        when(lessons.questionsOutsideLessonSkills(practiceVersion.getId(), lessonId)).thenReturn(List.of(
                new SkillMismatch("Q-LISTEN", com.ieltspath.content.domain.vo.Skill.LISTENING)));
        hasOneReadingQuestion(practiceVersion.getId());

        assertThatThrownBy(() -> publishContentPackageUseCase.execute(
                new PublishContentPackageCommand(practice.getId(), practiceVersion.getId(), userId)))
                .isInstanceOf(InvalidPackageLessonException.class)
                .hasMessageContaining("Câu sai kỹ năng: Q-LISTEN (Nghe)");
        verify(contentPackageRepository, never()).save(any());
        assertThat(practice.getStatus()).isEqualTo(PublicationStatus.DRAFT);
    }

    @ParameterizedTest
    @CsvSource({"PRACTICE_SET,LEARNING", "TOPIC_TEST,LEARNING", "MOCK_TEST,EXAM", "PLACEMENT_TEST,PLACEMENT"})
    void questionsMustMatchThePackagesPurposeBeforePublishing(PackageType type, QuestionPurpose requiredPurpose) {
        ContentPackage pkg = ContentPackage.create("PURPOSE-CHECK", "Purpose", type, null, null, null,
                type == PackageType.PLACEMENT_TEST ? com.ieltspath.content.domain.vo.PlacementPool.BAND_5_9 : null);
        ContentPackageVersion draft = ContentPackageVersion.create(pkg.getId(), 1, "{}");
        pkg.addVersion(draft);
        when(contentPackageRepository.findById(pkg.getId())).thenReturn(Optional.of(pkg));
        when(lessons.questionsWithWrongPurpose(draft.getId(), requiredPurpose)).thenReturn(List.of("Q-WRONG"));

        assertThatThrownBy(() -> publishContentPackageUseCase.execute(
                new PublishContentPackageCommand(pkg.getId(), draft.getId(), userId)))
                .satisfies(error -> assertThat(refusals(error)).anySatisfy(refusal -> assertThat(refusal)
                        .isInstanceOf(QuestionPurposeMismatchException.class)
                        .hasMessageContaining("Q-WRONG")
                        .hasMessageNotContaining(requiredPurpose.name())));
        verify(contentPackageRepository, never()).save(any());
        assertThat(pkg.getStatus()).isEqualTo(PublicationStatus.DRAFT);
        assertThat(draft.getStatus()).isEqualTo(PublicationStatus.DRAFT);
        InOrder checks = inOrder(lessons);
        checks.verify(lessons).lockQuestionsForPublishing(draft.getId());
        checks.verify(lessons).questionsUsedElsewhere(draft.getId());
        checks.verify(lessons).questionsWithWrongPurpose(draft.getId(), requiredPurpose);
    }

    @ParameterizedTest
    @CsvSource({"READING,MULTIPLE_CHOICE", "LISTENING,FILL_IN_BLANK"})
    void supportedPracticeTestsWithObjectiveQuestionsCanBePublished(String skill, QuestionType questionType) {
        ContentPackage practice = practiceTest("IELTS_SPACE_PRO");
        ContentPackageVersion draft = practice.getVersions().getFirst();
        UUID questionVersionId = UUID.randomUUID();
        when(contentPackageRepository.findById(practice.getId())).thenReturn(Optional.of(practice));
        when(lessons.practiceTestPublishIssues(draft.getId())).thenReturn(List.of());
        when(lessons.questionsUsedElsewhere(draft.getId())).thenReturn(List.of());
        when(lessons.questionsWithWrongPurpose(draft.getId(), QuestionPurpose.EXAM)).thenReturn(List.of());
        when(lessons.packageQuestionSpecs(draft.getId())).thenReturn(List.of(new PackageQuestionSpec(
                questionVersionId, questionType, com.ieltspath.content.domain.vo.Skill.valueOf(skill),
                questionType == QuestionType.FILL_IN_BLANK ? "{\"type\":\"FILL\",\"accepted\":[\"answer\"]}"
                        : "{\"type\":\"CHOICE\",\"correct\":\"A\"}")));
        when(contentPackageRepository.save(any(ContentPackage.class))).thenAnswer(inv -> inv.getArgument(0));

        var result = publishContentPackageUseCase.execute(
                new PublishContentPackageCommand(practice.getId(), draft.getId(), userId));

        assertThat(result.status()).isEqualTo(PublicationStatus.PUBLISHED);
        assertThat(result.currentPublishedVersionId()).isEqualTo(draft.getId());
        verify(lessons).questionsWithWrongPurpose(draft.getId(), QuestionPurpose.EXAM);
        verify(contentPackageRepository).save(practice);
    }

    @Test
    void aPracticeTestWithAnUnknownSourceCannotBePublished() {
        ContentPackage practice = practiceTest("UNKNOWN_SOURCE");
        when(contentPackageRepository.findById(practice.getId())).thenReturn(Optional.of(practice));
        hasOneReadingQuestion(practice.getVersions().getFirst().getId());

        assertThatThrownBy(() -> publishContentPackageUseCase.execute(new PublishContentPackageCommand(
                practice.getId(), practice.getVersions().getFirst().getId(), userId)))
                .isInstanceOf(InvalidContentStateException.class)
                .hasMessageContaining("nguồn đề được hỗ trợ");
        verify(contentPackageRepository, never()).save(any());
    }

    @Test
    void aPracticeTestWithoutASourceIsAnInternalCheckpointAndCanBePublished() {
        ContentPackage checkpoint = practiceTest(null);
        ContentPackageVersion draft = checkpoint.getVersions().getFirst();
        when(contentPackageRepository.findById(checkpoint.getId())).thenReturn(Optional.of(checkpoint));
        when(lessons.practiceTestPublishIssues(draft.getId())).thenReturn(List.of());
        when(lessons.questionsUsedElsewhere(draft.getId())).thenReturn(List.of());
        when(lessons.questionsWithWrongPurpose(draft.getId(), QuestionPurpose.EXAM)).thenReturn(List.of());
        when(lessons.packageQuestionSpecs(draft.getId())).thenReturn(List.of(new PackageQuestionSpec(
                UUID.randomUUID(), QuestionType.MULTIPLE_CHOICE, com.ieltspath.content.domain.vo.Skill.READING,
                "{\"type\":\"CHOICE\",\"correct\":\"A\"}")));
        when(contentPackageRepository.save(any(ContentPackage.class))).thenAnswer(inv -> inv.getArgument(0));

        var result = publishContentPackageUseCase.execute(
                new PublishContentPackageCommand(checkpoint.getId(), draft.getId(), userId));

        assertThat(result.status()).isEqualTo(PublicationStatus.PUBLISHED);
    }

    @Test
    void practiceTestQuestionsMustHaveExamPurpose() {
        ContentPackage practice = practiceTest("IELTS_SPACE_PRO");
        ContentPackageVersion draft = practice.getVersions().getFirst();
        when(contentPackageRepository.findById(practice.getId())).thenReturn(Optional.of(practice));
        when(lessons.practiceTestPublishIssues(draft.getId())).thenReturn(List.of());
        when(lessons.questionsUsedElsewhere(draft.getId())).thenReturn(List.of());
        when(lessons.questionsWithWrongPurpose(draft.getId(), QuestionPurpose.EXAM)).thenReturn(List.of("Q-LEARN"));
        hasOneReadingQuestion(draft.getId());

        assertThatThrownBy(() -> publishContentPackageUseCase.execute(
                new PublishContentPackageCommand(practice.getId(), draft.getId(), userId)))
                .isInstanceOf(QuestionPurposeMismatchException.class)
                .hasMessageContaining("Bài thi")
                .hasMessageContaining("Q-LEARN");
        verify(lessons).questionsWithWrongPurpose(draft.getId(), QuestionPurpose.EXAM);
        verify(contentPackageRepository, never()).save(any());
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "Mỗi phần cần số Part riêng từ 1 đến 4, và cả đề chỉ gồm một kỹ năng Đọc, Nghe hoặc Viết",
            "Đề luyện chưa hỗ trợ nhóm câu chọn nhiều đáp án"
    })
    void practiceTestStructureIssuesBlockPublishing(String issue) {
        ContentPackage practice = practiceTest("C10_C20");
        ContentPackageVersion draft = practice.getVersions().getFirst();
        when(contentPackageRepository.findById(practice.getId())).thenReturn(Optional.of(practice));
        when(lessons.practiceTestPublishIssues(draft.getId())).thenReturn(List.of(issue));
        hasOneReadingQuestion(draft.getId());

        assertThatThrownBy(() -> publishContentPackageUseCase.execute(
                new PublishContentPackageCommand(practice.getId(), draft.getId(), userId)))
                .isInstanceOf(InvalidContentStateException.class)
                .hasMessageContaining(issue);
        verify(contentPackageRepository, never()).save(any());
    }

    @Test
    void practiceTestsRejectEmptyOrNonGradableQuestionSets() {
        ContentPackage practice = practiceTest("OTHER");
        ContentPackageVersion draft = practice.getVersions().getFirst();
        when(contentPackageRepository.findById(practice.getId())).thenReturn(Optional.of(practice));
        when(lessons.practiceTestPublishIssues(draft.getId())).thenReturn(List.of());
        when(lessons.questionsUsedElsewhere(draft.getId())).thenReturn(List.of());
        when(lessons.questionsWithWrongPurpose(draft.getId(), QuestionPurpose.EXAM)).thenReturn(List.of());
        when(lessons.packageQuestionSpecs(draft.getId())).thenReturn(List.of());

        assertThatThrownBy(() -> publishContentPackageUseCase.execute(
                new PublishContentPackageCommand(practice.getId(), draft.getId(), userId)))
                .isInstanceOf(InvalidContentStateException.class)
                .hasMessageContaining("chấm tự động được");
        verify(contentPackageRepository, never()).save(any());
    }

    @Test
    void writingPracticeTestsWithAValidEssaySpecCanBePublished() {
        ContentPackage practice = practiceTest("IELTS_SPACE_PRO");
        ContentPackageVersion draft = practice.getVersions().getFirst();
        when(contentPackageRepository.findById(practice.getId())).thenReturn(Optional.of(practice));
        when(lessons.practiceTestPublishIssues(draft.getId())).thenReturn(List.of());
        when(lessons.questionsUsedElsewhere(draft.getId())).thenReturn(List.of());
        when(lessons.questionsWithWrongPurpose(draft.getId(), QuestionPurpose.EXAM)).thenReturn(List.of());
        when(lessons.packageQuestionSpecs(draft.getId())).thenReturn(List.of(new PackageQuestionSpec(
                UUID.randomUUID(), QuestionType.ESSAY, com.ieltspath.content.domain.vo.Skill.WRITING,
                "{\"type\":\"ESSAY\",\"task\":\"TASK_2\",\"minWords\":250,\"passBand\":5.5}")));
        when(contentPackageRepository.save(any(ContentPackage.class))).thenAnswer(inv -> inv.getArgument(0));

        var result = publishContentPackageUseCase.execute(
                new PublishContentPackageCommand(practice.getId(), draft.getId(), userId));

        assertThat(result.status()).isEqualTo(PublicationStatus.PUBLISHED);
    }

    @Test
    void writingPracticeTestsRejectAnEssayWithoutAValidPassBand() {
        ContentPackage practice = practiceTest("IELTS_SPACE_PRO");
        ContentPackageVersion draft = practice.getVersions().getFirst();
        when(contentPackageRepository.findById(practice.getId())).thenReturn(Optional.of(practice));
        when(lessons.practiceTestPublishIssues(draft.getId())).thenReturn(List.of());
        when(lessons.questionsUsedElsewhere(draft.getId())).thenReturn(List.of());
        when(lessons.questionsWithWrongPurpose(draft.getId(), QuestionPurpose.EXAM)).thenReturn(List.of());
        when(lessons.packageQuestionSpecs(draft.getId())).thenReturn(List.of(new PackageQuestionSpec(
                UUID.randomUUID(), QuestionType.ESSAY, com.ieltspath.content.domain.vo.Skill.WRITING,
                "{\"type\":\"ESSAY\",\"task\":\"TASK_2\",\"minWords\":250,\"passBand\":5.3}")));

        assertThatThrownBy(() -> publishContentPackageUseCase.execute(
                new PublishContentPackageCommand(practice.getId(), draft.getId(), userId)))
                .isInstanceOf(InvalidContentStateException.class)
                .hasMessageContaining("bài viết có band đạt");
        verify(contentPackageRepository, never()).save(any());
    }

    @ParameterizedTest
    @ValueSource(strings = {"ESSAY", "SPEAKING"})
    void practiceTestsRejectWritingAndSpeakingQuestions(String typeName) {
        ContentPackage practice = practiceTest("OTHER");
        ContentPackageVersion draft = practice.getVersions().getFirst();
        QuestionType questionType = QuestionType.valueOf(typeName);
        when(contentPackageRepository.findById(practice.getId())).thenReturn(Optional.of(practice));
        when(lessons.practiceTestPublishIssues(draft.getId())).thenReturn(List.of());
        when(lessons.questionsUsedElsewhere(draft.getId())).thenReturn(List.of());
        when(lessons.questionsWithWrongPurpose(draft.getId(), QuestionPurpose.EXAM)).thenReturn(List.of());
        when(lessons.packageQuestionSpecs(draft.getId())).thenReturn(List.of(new PackageQuestionSpec(
                UUID.randomUUID(), questionType, questionType == QuestionType.ESSAY
                ? com.ieltspath.content.domain.vo.Skill.WRITING : com.ieltspath.content.domain.vo.Skill.SPEAKING,
                "{\"type\":\"CHOICE\",\"correct\":\"A\"}")));

        assertThatThrownBy(() -> publishContentPackageUseCase.execute(
                new PublishContentPackageCommand(practice.getId(), draft.getId(), userId)))
                .isInstanceOf(InvalidContentStateException.class)
                .hasMessageContaining("chấm tự động được");
        verify(contentPackageRepository, never()).save(any());
    }

    private static ContentPackage practiceTest(String source) {
        ContentPackage pkg = ContentPackage.create("PT-UNIT-" + UUID.randomUUID(), "Practice test",
                PackageType.PRACTICE_TEST, null, null, source);
        pkg.addVersion(ContentPackageVersion.create(pkg.getId(), 1, "{}"));
        return pkg;
    }

    @Test
    void practiceTestCannotPublishAQuestionOwnedByAnotherPackage() {
        ContentPackage practice = practiceTest("IELTS_SPACE_PRO");
        ContentPackageVersion draft = practice.getVersions().getFirst();
        when(contentPackageRepository.findById(practice.getId())).thenReturn(Optional.of(practice));
        hasOneReadingQuestion(draft.getId());
        when(lessons.questionsUsedElsewhere(draft.getId())).thenReturn(List.of(
                new QuestionUsageConflict(UUID.randomUUID(), QuestionUsageConflict.OwnerType.LESSON, "L1")));

        assertThatThrownBy(() -> publishContentPackageUseCase.execute(
                new PublishContentPackageCommand(practice.getId(), draft.getId(), userId)))
                .isInstanceOf(QuestionAlreadyUsedException.class);
        verify(contentPackageRepository, never()).save(any());
    }

    @Test
    void practiceTestEssayWithoutPassBandCannotPublish() {
        ContentPackage practice = practiceTest("IELTS_SPACE_PRO");
        ContentPackageVersion draft = practice.getVersions().getFirst();
        when(contentPackageRepository.findById(practice.getId())).thenReturn(Optional.of(practice));
        when(lessons.packageQuestionSpecs(draft.getId())).thenReturn(List.of(new PackageQuestionSpec(
                UUID.randomUUID(), QuestionType.ESSAY, com.ieltspath.content.domain.vo.Skill.WRITING,
                "{\"type\":\"ESSAY\",\"task\":\"TASK_2\"}")));

        assertThatThrownBy(() -> publishContentPackageUseCase.execute(
                new PublishContentPackageCommand(practice.getId(), draft.getId(), userId)))
                .isInstanceOf(InvalidContentStateException.class);
        verify(contentPackageRepository, never()).save(any());
    }

    @Test
    void onlyTheFirstTenConflictsAreListed() {
        when(contentPackageRepository.findById(contentPackage.getId())).thenReturn(Optional.of(contentPackage));
        List<QuestionUsageConflict> eleven = new java.util.ArrayList<>();
        for (int i = 1; i <= 11; i++) {
            eleven.add(new QuestionUsageConflict(UUID.randomUUID(), QuestionUsageConflict.OwnerType.LESSON, "L" + i));
        }
        when(lessons.questionsUsedElsewhere(versionId)).thenReturn(eleven);
        hasOneReadingQuestion(versionId);

        assertThatThrownBy(() -> publishContentPackageUseCase.execute(
                new PublishContentPackageCommand(contentPackage.getId(), versionId, userId)))
                .isInstanceOf(QuestionAlreadyUsedException.class)
                .satisfies(error -> {
                    assertThat(((QuestionAlreadyUsedException) error).getConflicts()).containsExactlyElementsOf(eleven.subList(0, 10));
                    assertThat(error.getMessage()).doesNotContain("LESSON", eleven.getFirst().questionId().toString());
                });
    }

    @Test
    void aPracticeSetThatPassesEveryCheckIsPublished() {
        UUID lessonId = UUID.randomUUID();
        ContentPackage practice = ContentPackage.create("PS-OK", "Practice", PackageType.PRACTICE_SET, null, lessonId);
        ContentPackageVersion draft = ContentPackageVersion.create(practice.getId(), 1, "{}");
        practice.addVersion(draft);
        when(contentPackageRepository.findById(practice.getId())).thenReturn(Optional.of(practice));
        when(lessons.packageVersionLeavesLessonSkills(draft.getId(), lessonId)).thenReturn(false);
        when(lessons.questionsUsedElsewhere(draft.getId())).thenReturn(List.of());
        when(lessons.questionsWithWrongPurpose(draft.getId(), QuestionPurpose.LEARNING)).thenReturn(List.of());
        when(lessons.packageQuestionSpecs(draft.getId())).thenReturn(List.of(new PackageQuestionSpec(UUID.randomUUID(),
                QuestionType.MULTIPLE_CHOICE, com.ieltspath.content.domain.vo.Skill.READING,
                "{\"type\":\"CHOICE\",\"correct\":\"A\"}")));
        when(contentPackageRepository.save(any(ContentPackage.class))).thenAnswer(inv -> inv.getArgument(0));

        var result = publishContentPackageUseCase.execute(new PublishContentPackageCommand(practice.getId(), draft.getId(), userId));

        assertThat(result.status()).isEqualTo(PublicationStatus.PUBLISHED);
        assertThat(result.currentPublishedVersionId()).isEqualTo(draft.getId());
    }

    private static final String SHORT_SPEC = "{\"type\":\"ESSAY\",\"task\":\"SHORT\",\"format\":\"PARAGRAPH\","
            + "\"minWords\":20,\"maxWords\":80,\"checklist\":[{\"code\":\"OV_TREND\","
            + "\"knowledgePointCode\":\"W_OVERVIEW\",\"criterion\":\"States the main trend\"}]}";

    private ContentPackage practiceSetWith(String answerSpec) {
        UUID lessonId = UUID.randomUUID();
        ContentPackage practice = ContentPackage.create("PS-SHORT-" + UUID.randomUUID(), "Practice",
                PackageType.PRACTICE_SET, null, lessonId);
        ContentPackageVersion draft = ContentPackageVersion.create(practice.getId(), 1, "{}");
        practice.addVersion(draft);
        when(contentPackageRepository.findById(practice.getId())).thenReturn(Optional.of(practice));
        when(lessons.packageVersionLeavesLessonSkills(draft.getId(), lessonId)).thenReturn(false);
        when(lessons.questionsUsedElsewhere(draft.getId())).thenReturn(List.of());
        when(lessons.questionsWithWrongPurpose(draft.getId(), QuestionPurpose.LEARNING)).thenReturn(List.of());
        when(lessons.packageQuestionSpecs(draft.getId())).thenReturn(List.of(new PackageQuestionSpec(UUID.randomUUID(),
                QuestionType.ESSAY, com.ieltspath.content.domain.vo.Skill.WRITING, answerSpec)));
        return practice;
    }

    @Test
    void aPracticeSetWithAShortWritingPromptNeedsNoPassBand() {
        ContentPackage practice = practiceSetWith(SHORT_SPEC);
        when(contentPackageRepository.save(any(ContentPackage.class))).thenAnswer(inv -> inv.getArgument(0));

        var result = publishContentPackageUseCase.execute(new PublishContentPackageCommand(practice.getId(),
                practice.getVersions().getFirst().getId(), userId));

        assertThat(result.status()).isEqualTo(PublicationStatus.PUBLISHED);
    }

    @ParameterizedTest
    @ValueSource(strings = {"TOPIC_TEST", "COURSE_TEST"})
    void aTestPackageRefusesAShortWritingPrompt(String typeName) {
        PackageType type = PackageType.valueOf(typeName);
        ContentPackage pkg = type == PackageType.TOPIC_TEST
                ? ContentPackage.createFinalTest("SHORT-TEST", "Test", type, null, UUID.randomUUID(), null)
                : ContentPackage.createFinalTest("SHORT-TEST", "Test", type, null, null, UUID.randomUUID());
        ContentPackageVersion draft = ContentPackageVersion.create(pkg.getId(), 1, "{}");
        pkg.addVersion(draft);
        when(contentPackageRepository.findById(pkg.getId())).thenReturn(Optional.of(pkg));
        when(lessons.packageQuestionSpecs(draft.getId())).thenReturn(List.of(new PackageQuestionSpec(UUID.randomUUID(),
                QuestionType.ESSAY, com.ieltspath.content.domain.vo.Skill.WRITING, SHORT_SPEC)));

        assertThatThrownBy(() -> publishContentPackageUseCase.execute(
                new PublishContentPackageCommand(pkg.getId(), draft.getId(), userId)))
                .isInstanceOf(InvalidContentStateException.class)
                .hasMessageContaining("chỉ dùng được trong bộ luyện tập");
        verify(contentPackageRepository, never()).save(any());
    }

    @Test
    void aPracticeTestRefusesAShortWritingPrompt() {
        ContentPackage practice = practiceTest("IELTS_SPACE_PRO");
        ContentPackageVersion draft = practice.getVersions().getFirst();
        when(contentPackageRepository.findById(practice.getId())).thenReturn(Optional.of(practice));
        when(lessons.practiceTestPublishIssues(draft.getId())).thenReturn(List.of());
        when(lessons.packageQuestionSpecs(draft.getId())).thenReturn(List.of(new PackageQuestionSpec(UUID.randomUUID(),
                QuestionType.ESSAY, com.ieltspath.content.domain.vo.Skill.WRITING, SHORT_SPEC)));

        assertThatThrownBy(() -> publishContentPackageUseCase.execute(
                new PublishContentPackageCommand(practice.getId(), draft.getId(), userId)))
                .isInstanceOf(InvalidContentStateException.class)
                .hasMessageContaining("chỉ dùng được trong bộ luyện tập");
        verify(contentPackageRepository, never()).save(any());
    }

    @Test
    void aPracticeSetWithAnIncompleteShortWritingPromptCannotPublish() {
        ContentPackage practice = practiceSetWith("{\"type\":\"ESSAY\",\"task\":\"SHORT\",\"format\":\"PARAGRAPH\","
                + "\"minWords\":20,\"maxWords\":80,\"checklist\":[]}");

        assertThatThrownBy(() -> publishContentPackageUseCase.execute(new PublishContentPackageCommand(practice.getId(),
                practice.getVersions().getFirst().getId(), userId)))
                .isInstanceOf(InvalidContentStateException.class);
        verify(contentPackageRepository, never()).save(any());
    }

    @Test
    void aFailedSecondVersionLeavesTheFirstOneLive() {
        version.publish(userId);
        contentPackage.publishVersion(versionId);
        ContentPackageVersion second = ContentPackageVersion.create(contentPackage.getId(), 2, "{}");
        contentPackage.addVersion(second);
        when(contentPackageRepository.findById(contentPackage.getId())).thenReturn(Optional.of(contentPackage));
        hasOneReadingQuestion(second.getId());
        when(lessons.questionsUsedElsewhere(second.getId())).thenReturn(List.of(
                new QuestionUsageConflict(UUID.randomUUID(), QuestionUsageConflict.OwnerType.LESSON, "L1")));

        assertThatThrownBy(() -> publishContentPackageUseCase.execute(
                new PublishContentPackageCommand(contentPackage.getId(), second.getId(), userId)))
                .isInstanceOf(QuestionAlreadyUsedException.class);

        assertThat(contentPackage.getCurrentPublishedVersionId()).isEqualTo(versionId);
        assertThat(contentPackage.getStatus()).isEqualTo(PublicationStatus.PUBLISHED);
        assertThat(second.getStatus()).isEqualTo(PublicationStatus.DRAFT);
        verify(contentPackageRepository, never()).save(any());
    }

    @Test
    void aSecondVersionBecomesCurrentAndTheFirstStaysPublished() {
        version.publish(userId);
        contentPackage.publishVersion(versionId);
        ContentPackageVersion second = ContentPackageVersion.create(contentPackage.getId(), 2, "{}");
        contentPackage.addVersion(second);
        when(lessons.packageQuestionSpecs(second.getId())).thenReturn(List.of(new PackageQuestionSpec(
                UUID.randomUUID(), QuestionType.MULTIPLE_CHOICE, com.ieltspath.content.domain.vo.Skill.READING,
                "{\"type\":\"CHOICE\",\"correct\":\"A\"}")));
        when(contentPackageRepository.findById(contentPackage.getId())).thenReturn(Optional.of(contentPackage));
        when(contentPackageRepository.save(any(ContentPackage.class))).thenAnswer(inv -> inv.getArgument(0));

        var result = publishContentPackageUseCase.execute(
                new PublishContentPackageCommand(contentPackage.getId(), second.getId(), userId));

        assertThat(result.currentPublishedVersionId()).isEqualTo(second.getId());
        assertThat(second.getStatus()).isEqualTo(PublicationStatus.PUBLISHED);
        assertThat(version.getStatus()).isEqualTo(PublicationStatus.PUBLISHED);
    }

    @Test
    void aWrongSkillDoesNotHideTheOtherChecks() {
        UUID lessonId = UUID.randomUUID();
        ContentPackage practice = ContentPackage.create("PS-SKILL", "Practice", PackageType.PRACTICE_SET, null, lessonId);
        ContentPackageVersion draft = ContentPackageVersion.create(practice.getId(), 1, "{}");
        practice.addVersion(draft);
        when(contentPackageRepository.findById(practice.getId())).thenReturn(Optional.of(practice));
        when(lessons.packageVersionLeavesLessonSkills(draft.getId(), lessonId)).thenReturn(true);

        assertThatThrownBy(() -> publishContentPackageUseCase.execute(
                new PublishContentPackageCommand(practice.getId(), draft.getId(), userId)))
                .satisfies(error -> assertThat(refusals(error))
                        .anySatisfy(refusal -> assertThat(refusal).isInstanceOf(InvalidPackageLessonException.class)));
        verify(lessons).lockQuestionsForPublishing(draft.getId());
        verify(lessons).questionsUsedElsewhere(draft.getId());
        verify(contentPackageRepository, never()).save(any());
    }
}
