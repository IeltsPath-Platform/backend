package com.ieltspath.content.api.controller;

import com.ieltspath.content.api.exception.GlobalExceptionHandler;
import com.ieltspath.content.application.result.LessonContentResult;
import com.ieltspath.content.application.result.PackageVersionContentResult;
import com.ieltspath.content.application.result.TopicSequenceResult;
import com.ieltspath.content.application.result.LessonPracticeSetResult;
import com.ieltspath.content.application.result.LessonPracticeSetsResult;
import com.ieltspath.content.application.result.PracticeSetResult;
import com.ieltspath.content.application.command.CountPracticeSetsCommand;
import com.ieltspath.content.application.usecase.CountAvailablePracticeSetsUseCase;
import com.ieltspath.content.application.usecase.GetActiveKnowledgePrerequisitesUseCase;
import com.ieltspath.content.application.usecase.GetLessonContentUseCase;
import com.ieltspath.content.application.usecase.GetLessonPracticeSetsUseCase;
import com.ieltspath.content.application.usecase.GetTopicPracticeSetsUseCase;
import com.ieltspath.content.application.usecase.GetPackageVersionContentUseCase;
import com.ieltspath.content.application.usecase.GetTopicLessonsUseCase;
import com.ieltspath.content.application.usecase.GetTopicSequenceUseCase;
import com.ieltspath.content.application.usecase.GetTopicTestPackagesUseCase;
import com.ieltspath.content.application.usecase.ResolvePracticeTestKeysUseCase;
import com.ieltspath.content.application.usecase.SearchPracticeSetsUseCase;
import com.ieltspath.content.domain.exception.LessonNotFoundException;
import com.ieltspath.content.domain.exception.TopicNotFoundException;
import com.ieltspath.content.domain.vo.AssetType;
import com.ieltspath.content.domain.vo.BlockType;
import com.ieltspath.content.domain.vo.CefrLevel;
import com.ieltspath.content.domain.vo.LessonBlockKind;
import com.ieltspath.content.domain.vo.PackageType;
import com.ieltspath.content.domain.vo.Skill;
import com.ieltspath.content.domain.vo.MediaReferencePolicy;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.validation.beanvalidation.LocalValidatorFactoryBean;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.math.BigDecimal;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class InternalLearningContentControllerTest {
    @Test
    void placementPoolFilterIsForwardedAndUnknownValueRejected() throws Exception {
        var pool = com.ieltspath.content.domain.vo.PlacementPool.BAND_0_3;
        when(placementTests.execute(pool)).thenReturn(List.of());
        mockMvc.perform(get("/internal/learning-content/placement-packages").param("pool", "BAND_0_3"))
                .andExpect(status().isOk());
        verify(placementTests).execute(pool);
        mockMvc.perform(get("/internal/learning-content/placement-packages").param("pool", "UNKNOWN"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void withoutAPoolOnlyTheFullLengthPoolIsRequestedSoALearningInstanceThatTakesTheFirstExamIsSafe() throws Exception {
        when(placementTests.execute(com.ieltspath.content.domain.vo.PlacementPool.BAND_5_9)).thenReturn(List.of());
        mockMvc.perform(get("/internal/learning-content/placement-packages")).andExpect(status().isOk());
        verify(placementTests).execute(com.ieltspath.content.domain.vo.PlacementPool.BAND_5_9);
        verify(placementTests, never()).execute(null);
    }

    @Test
    void poolAllRequestsEveryPool() throws Exception {
        when(placementTests.execute(null)).thenReturn(List.of());
        mockMvc.perform(get("/internal/learning-content/placement-packages").param("pool", "ALL"))
                .andExpect(status().isOk());
        verify(placementTests).execute(null);
    }

    @Test
    void nonPlacementVersionSerializesNullPool() throws Exception {
        UUID version = UUID.randomUUID();
        when(packageVersion.execute(version)).thenReturn(new PackageVersionContentResult(version, UUID.randomUUID(),
                PackageType.PRACTICE_SET, null, "{}", List.of(), null));
        mockMvc.perform(get("/internal/learning-content/package-versions/{id}", version))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.placementPool").value(org.hamcrest.Matchers.nullValue()));
        verify(packageVersion).execute(version);
    }

    @Test
    void placementVersionSerializesPool() throws Exception {
        UUID version = UUID.randomUUID();
        when(packageVersion.execute(version)).thenReturn(new PackageVersionContentResult(version, UUID.randomUUID(),
                PackageType.PLACEMENT_TEST, null, "{}", List.of(), com.ieltspath.content.domain.vo.PlacementPool.BAND_3_5));
        mockMvc.perform(get("/internal/learning-content/package-versions/{id}", version))
                .andExpect(status().isOk()).andExpect(jsonPath("$.placementPool").value("BAND_3_5"));
    }

    @Test
    void versionCarriesThePackageTitle() throws Exception {
        UUID version = UUID.randomUUID();
        when(packageVersion.execute(version)).thenReturn(new PackageVersionContentResult(version, UUID.randomUUID(),
                PackageType.PRACTICE_TEST, null, "{}", List.of(), null, null, "Speaking Test 3"));
        mockMvc.perform(get("/internal/learning-content/package-versions/{id}", version))
                .andExpect(status().isOk()).andExpect(jsonPath("$.title").value("Speaking Test 3"));
    }

    @Test
    void practiceSkillFilterIsForwardedAndSetSkillsAreSerialized() throws Exception {
        UUID lessonId = UUID.randomUUID();
        var filter = java.util.Optional.of(Skill.READING);
        var set = new LessonPracticeSetResult(lessonId, UUID.randomUUID(), UUID.randomUUID(), "PURE_R", "Reading",
                3, List.of(), null, List.of(Skill.READING));
        when(lessonPracticeSets.execute(lessonId, filter)).thenReturn(List.of(set));
        mockMvc.perform(get("/internal/learning-content/lessons/{id}/practice-sets", lessonId).param("skill", "READING"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].skills[0]").value("READING"));
        verify(lessonPracticeSets).execute(lessonId, filter);
    }

    @Test
    void invalidPracticeSkillFilterIsRejected() throws Exception {
        mockMvc.perform(get("/internal/learning-content/lessons/{id}/practice-sets", UUID.randomUUID())
                        .param("skill", "FOO"))
                .andExpect(status().isBadRequest());
        mockMvc.perform(get("/internal/learning-content/lessons/{id}/practice-sets", UUID.randomUUID())
                        .param("skill", "ALL"))
                .andExpect(status().isBadRequest());
    }

    private final com.ieltspath.content.application.usecase.GetCourseTestPackagesUseCase courseTests =
            mock(com.ieltspath.content.application.usecase.GetCourseTestPackagesUseCase.class);

    @Test
    void sequenceCarriesCourseMetadataAndCourseTestPackagesUseTheExistingShape() throws Exception {
        UUID course = UUID.randomUUID();
        UUID pkg = UUID.randomUUID();
        UUID version = UUID.randomUUID();
        UUID knowledgePointId = UUID.randomUUID();
        var knowledgePoint = new TopicSequenceResult.KnowledgePointEntry(knowledgePointId, UUID.randomUUID(),
                "G55_COMPLEX_SENTENCES", "Complex sentences", com.ieltspath.content.domain.vo.LearningType.CONCEPT,
                Skill.ALL, null, true, CefrLevel.B1, "Can use a subordinate clause.", "Basic clauses", "Reduced clauses");
        when(topicSequence.execute(false)).thenReturn(List.of(new TopicSequenceResult(UUID.randomUUID(), "TOPIC", "Topic",
                1, null, List.of(knowledgePoint), Skill.READING, false,
                new TopicSequenceResult.CourseEntry(course, "IELTS_5_5", "IELTS 5.5", new java.math.BigDecimal("5.5"),
                        true, true, "content-image/u/cover.png", "Course"))));
        when(courseTests.execute(course)).thenReturn(List.of(
                new com.ieltspath.content.application.result.TopicTestPackageResult(pkg, version, "FINAL")));
        mockMvc.perform(get("/internal/learning-content/topic-sequence"))
                .andExpect(status().isOk()).andExpect(jsonPath("$[0].course.courseId").value(course.toString()))
                .andExpect(jsonPath("$[0].course.bandLevel").value(5.5))
                .andExpect(jsonPath("$[0].course.hasCourseTest").value(true))
                .andExpect(jsonPath("$[0].course.coverImageUrl").doesNotExist())
                .andExpect(jsonPath("$[0].knowledgePoints[0].cefrLevel").value("B1"))
                .andExpect(jsonPath("$[0].knowledgePoints[0].canDo").value("Can use a subordinate clause."))
                .andExpect(jsonPath("$[0].knowledgePoints[0].scopeIn").value("Basic clauses"))
                .andExpect(jsonPath("$[0].knowledgePoints[0].scopeOut").value("Reduced clauses"));
        mockMvc.perform(get("/internal/learning-content/courses/{id}/test-packages", course))
                .andExpect(status().isOk()).andExpect(jsonPath("$[0].packageId").value(pkg.toString()))
                .andExpect(jsonPath("$[0].packageVersionId").value(version.toString()))
                .andExpect(jsonPath("$[0].code").value("FINAL"));
    }
    @Test
    void placementPackagesUseTheExistingPackageShape() throws Exception {
        UUID pkg = UUID.randomUUID();
        UUID version = UUID.randomUUID();
        when(placementTests.execute(com.ieltspath.content.domain.vo.PlacementPool.BAND_5_9)).thenReturn(List.of(
                new com.ieltspath.content.application.result.PlacementPackageResult(pkg, version, "PLACEMENT",
                        com.ieltspath.content.domain.vo.PlacementPool.BAND_5_9)));
        mockMvc.perform(get("/internal/learning-content/placement-packages"))
                .andExpect(status().isOk()).andExpect(jsonPath("$[0].packageId").value(pkg.toString()))
                .andExpect(jsonPath("$[0].packageVersionId").value(version.toString()))
                .andExpect(jsonPath("$[0].code").value("PLACEMENT"))
                .andExpect(jsonPath("$[0].pool").value("BAND_5_9"));
    }

    @Test
    void staffErrorTypesListActiveCodesWithTheirReviewStatus() throws Exception {
        when(errorTypes.executeActive()).thenReturn(List.of(
                com.ieltspath.content.domain.aggregate.ErrorType.create("TENSE", "Sai thì",
                        com.ieltspath.content.domain.vo.ErrorCategory.GRAMMAR, 1, null, "Xác định mốc thời gian.")));
        mockMvc.perform(get("/internal/learning-content/error-types/staff"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].code").value("TENSE"))
                .andExpect(jsonPath("$[0].category").value("GRAMMAR"))
                .andExpect(jsonPath("$[0].severity").value(1))
                .andExpect(jsonPath("$[0].fixHint").value("Xác định mốc thời gian."))
                .andExpect(jsonPath("$[0].reviewStatus").value("DRAFT"));
    }

    private final GetTopicSequenceUseCase topicSequence = mock(GetTopicSequenceUseCase.class);
    private final com.ieltspath.content.application.usecase.GetFreeCourseIdsUseCase freeCourseIds =
            mock(com.ieltspath.content.application.usecase.GetFreeCourseIdsUseCase.class);
    private final GetTopicLessonsUseCase topicLessons = mock(GetTopicLessonsUseCase.class);
    private final GetLessonContentUseCase lessonContent = mock(GetLessonContentUseCase.class);
    private final GetTopicTestPackagesUseCase testPackages = mock(GetTopicTestPackagesUseCase.class);
    private final SearchPracticeSetsUseCase search = mock(SearchPracticeSetsUseCase.class);
    private final GetPackageVersionContentUseCase packageVersion = mock(GetPackageVersionContentUseCase.class);
    private final GetLessonPracticeSetsUseCase lessonPracticeSets = mock(GetLessonPracticeSetsUseCase.class);
    private final GetTopicPracticeSetsUseCase topicPracticeSets = mock(GetTopicPracticeSetsUseCase.class);
    private final CountAvailablePracticeSetsUseCase availability = mock(CountAvailablePracticeSetsUseCase.class);
    private final com.ieltspath.content.application.usecase.ListErrorTypesUseCase errorTypes =
            mock(com.ieltspath.content.application.usecase.ListErrorTypesUseCase.class);
    private final GetActiveKnowledgePrerequisitesUseCase activeKnowledgePrerequisites =
            mock(GetActiveKnowledgePrerequisitesUseCase.class);
    private final com.ieltspath.content.application.usecase.GetPlacementTestPackagesUseCase placementTests =
            mock(com.ieltspath.content.application.usecase.GetPlacementTestPackagesUseCase.class);
    private final com.ieltspath.content.application.usecase.GetMockTestPackagesUseCase mockTests =
            mock(com.ieltspath.content.application.usecase.GetMockTestPackagesUseCase.class);
    private final ResolvePracticeTestKeysUseCase resolvePracticeTestKeys = mock(ResolvePracticeTestKeysUseCase.class);
    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        LocalValidatorFactoryBean validator = new LocalValidatorFactoryBean();
        validator.afterPropertiesSet();
        mockMvc = MockMvcBuilders.standaloneSetup(new InternalLearningContentController(topicSequence, freeCourseIds, topicLessons,
                        lessonContent, testPackages, search, packageVersion, lessonPracticeSets, topicPracticeSets,
                        availability, courseTests, placementTests, mockTests, errorTypes, activeKnowledgePrerequisites,
                        resolvePracticeTestKeys, new MediaReferencePolicy("")))
                .setControllerAdvice(new GlobalExceptionHandler())
                .setValidator(validator)
                .build();
    }

    @Test
    void publishedMockExamsAreListedWithTheirPremiumTag() throws Exception {
        UUID packageId = UUID.randomUUID();
        UUID versionId = UUID.randomUUID();
        when(mockTests.execute()).thenReturn(List.of(
                new com.ieltspath.content.application.result.MockPackageResult(packageId, versionId, "MOCK-1", "Mock exam 1", true)));

        mockMvc.perform(get("/internal/learning-content/mock-packages"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].packageId").value(packageId.toString()))
                .andExpect(jsonPath("$[0].packageVersionId").value(versionId.toString()))
                .andExpect(jsonPath("$[0].code").value("MOCK-1"))
                .andExpect(jsonPath("$[0].premiumOnly").value(true));
    }

    @Test
    void freeCoursesAreListedByIdForTheLearningFlow() throws Exception {
        UUID free = UUID.randomUUID();
        when(freeCourseIds.execute()).thenReturn(java.util.Set.of(free));

        mockMvc.perform(get("/internal/learning-content/courses/free"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0]").value(free.toString()))
                .andExpect(jsonPath("$.length()").value(1));
    }

    @Test
    void approvedActiveErrorTypesIncludeTheirKnowledgePointId() throws Exception {
        UUID knowledgePointId = UUID.randomUUID();
        var errorType = com.ieltspath.content.domain.aggregate.ErrorType.create("LINKER_MISUSE", "Linker misuse",
                com.ieltspath.content.domain.vo.ErrorCategory.COHERENCE, 2, knowledgePointId, "Use a linker correctly.");
        when(errorTypes.executeApprovedActive()).thenReturn(List.of(errorType));

        mockMvc.perform(get("/internal/learning-content/error-types"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].code").value("LINKER_MISUSE"))
                .andExpect(jsonPath("$[0].knowledgePointId").value(knowledgePointId.toString()));
    }

    @Test
    void skillParameterLimitsApprovedCodesAndRejectsAnUnknownSkill() throws Exception {
        var writingCode = com.ieltspath.content.domain.aggregate.ErrorType.create("TENSE", "Tense",
                com.ieltspath.content.domain.vo.ErrorCategory.GRAMMAR, 1, null, "Use the right tense.");
        when(errorTypes.executeApprovedActive("WRITING")).thenReturn(List.of(writingCode));

        mockMvc.perform(get("/internal/learning-content/error-types").param("skill", "WRITING"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].code").value("TENSE"))
                .andExpect(jsonPath("$[0].fallback").value(false));
        mockMvc.perform(get("/internal/learning-content/error-types").param("skill", "MATH"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void topicSequenceCarriesEachTopicsSkillAndWhetherItHasAFinalTest() throws Exception {
        UUID writing = UUID.randomUUID();
        when(topicSequence.execute(false)).thenReturn(List.of(new TopicSequenceResult(writing, "DEMO_WRITING",
                "Writing cơ bản", 950, null, List.of(), Skill.WRITING, false)));

        mockMvc.perform(get("/internal/learning-content/topic-sequence"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].topicId").value(writing.toString()))
                .andExpect(jsonPath("$[0].code").value("DEMO_WRITING"))
                .andExpect(jsonPath("$[0].skill").value("WRITING"))
                .andExpect(jsonPath("$[0].hasTopicTest").value(false))
                .andExpect(jsonPath("$[0].knowledgePoints").isEmpty());
        verify(topicSequence).execute(false);
    }

    @Test
    void topicSequenceCanIncludeTrapMetadataOnRequest() throws Exception {
        UUID parentId = UUID.randomUUID();
        UUID trapId = UUID.randomUUID();
        var trap = new TopicSequenceResult.KnowledgePointEntry(trapId, UUID.randomUUID(), "TRAP_TEST_CODE",
                "Avoid this trap", com.ieltspath.content.domain.vo.LearningType.PROCEDURE, Skill.READING,
                "Fix hint", false, null, null, null, null, parentId, "TEST_CODE");
        when(topicSequence.execute(true)).thenReturn(List.of(new TopicSequenceResult(UUID.randomUUID(), "TOPIC",
                "Topic", 1, null, List.of(trap), Skill.READING, false)));

        mockMvc.perform(get("/internal/learning-content/topic-sequence").param("includeErrorTraps", "true"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].knowledgePoints[0].parentKnowledgePointId").value(parentId.toString()))
                .andExpect(jsonPath("$[0].knowledgePoints[0].errorCode").value("TEST_CODE"))
                .andExpect(jsonPath("$[0].knowledgePoints[0].hasPracticeSet").value(false));
        verify(topicSequence).execute(true);
    }

    @Test
    void activeKnowledgePointWithoutPrerequisitesIsReturnedWithAnEmptyList() throws Exception {
        UUID activeId = UUID.randomUUID();
        when(activeKnowledgePrerequisites.execute(List.of(activeId))).thenReturn(Map.of(activeId, List.of()));

        mockMvc.perform(post("/internal/learning-content/knowledge-points/prerequisites")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"ids\":[\"%s\"]}".formatted(activeId)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$['%s']".formatted(activeId)).isArray())
                .andExpect(jsonPath("$['%s']".formatted(activeId)).isEmpty());
    }

    @Test
    void missingAndInactiveKnowledgePointsAreOmittedFromPrerequisiteResponse() throws Exception {
        UUID inactiveId = UUID.randomUUID();
        UUID missingId = UUID.randomUUID();
        when(activeKnowledgePrerequisites.execute(List.of(inactiveId, missingId))).thenReturn(Map.of());

        mockMvc.perform(post("/internal/learning-content/knowledge-points/prerequisites")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"ids\":[\"%s\",\"%s\"]}".formatted(inactiveId, missingId)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$").isMap())
                .andExpect(jsonPath("$").isEmpty());
    }

    @Test
    void prerequisiteResponseContainsOnlyActivePrerequisites() throws Exception {
        UUID activeId = UUID.randomUUID();
        UUID activePrerequisiteId = UUID.randomUUID();
        when(activeKnowledgePrerequisites.execute(List.of(activeId))).thenReturn(
                Map.of(activeId, List.of(activePrerequisiteId)));

        mockMvc.perform(post("/internal/learning-content/knowledge-points/prerequisites")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"ids\":[\"%s\"]}".formatted(activeId)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$['%s'][0]".formatted(activeId)).value(activePrerequisiteId.toString()));
    }

    @Test
    void lessonAndTopicPracticeSetsCarryNoQuestionsOrAnswers() throws Exception {
        UUID lessonId = UUID.randomUUID();
        UUID topicId = UUID.randomUUID();
        UUID kp = UUID.randomUUID();
        LessonPracticeSetResult set = new LessonPracticeSetResult(lessonId, UUID.randomUUID(), UUID.randomUUID(),
                "PS-TF-A", "Luyện thêm", 3, List.of(kp), null);
        when(lessonPracticeSets.execute(lessonId)).thenReturn(List.of(set));
        when(topicPracticeSets.execute(topicId)).thenReturn(List.of(new LessonPracticeSetsResult(lessonId, List.of(set)),
                new LessonPracticeSetsResult(UUID.randomUUID(), List.of())));

        mockMvc.perform(get("/internal/learning-content/lessons/{id}/practice-sets", lessonId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].code").value("PS-TF-A"))
                .andExpect(jsonPath("$[0].questionCount").value(3))
                .andExpect(jsonPath("$[0].knowledgePointIds[0]").value(kp.toString()))
                .andExpect(jsonPath("$[0].requiredFeatureKey").value((Object) null))
                .andExpect(jsonPath("$[0].band").value((Object) null))
                .andExpect(jsonPath("$[0].answerSpec").doesNotExist())
                .andExpect(jsonPath("$[0].questions").doesNotExist());
        mockMvc.perform(get("/internal/learning-content/topics/{id}/practice-sets", topicId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.lessons[0].lessonId").value(lessonId.toString()))
                .andExpect(jsonPath("$.lessons[0].practiceSets[0].code").value("PS-TF-A"))
                .andExpect(jsonPath("$.lessons[1].practiceSets").isEmpty());
    }

    @Test
    void availabilityCountsPerKnowledgePointAndRejectsTooManyIds() throws Exception {
        UUID kp = UUID.randomUUID();
        when(availability.execute(any(CountPracticeSetsCommand.class))).thenReturn(Map.of(kp, 2));

        mockMvc.perform(post("/internal/learning-content/practice-sets/availability")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"knowledgePointIds\":[\"" + kp + "\"]}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.counts['" + kp + "']").value(2));

        StringBuilder many = new StringBuilder();
        for (int i = 0; i < 51; i++) many.append(i == 0 ? "" : ",").append('"').append(UUID.randomUUID()).append('"');
        mockMvc.perform(post("/internal/learning-content/practice-sets/availability")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"knowledgePointIds\":[" + many + "]}"))
                .andExpect(status().isBadRequest());
        mockMvc.perform(post("/internal/learning-content/practice-sets/availability")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"knowledgePointIds\":[]}"))
                .andExpect(status().isBadRequest());
        mockMvc.perform(post("/internal/learning-content/practice-sets/availability")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"knowledgePointIds\":[null]}"))
                .andExpect(status().isBadRequest());
        verify(availability, times(1)).execute(any());
    }

    @Test
    void lessonBlocksCarryOnlyTheirOwnFieldsAndAnswerSpecsAsJson() throws Exception {
        UUID lessonId = UUID.randomUUID();
        UUID kp = UUID.randomUUID();
        UUID questionId = UUID.randomUUID();
        when(lessonContent.execute(lessonId, false)).thenReturn(new LessonContentResult(lessonId, UUID.randomUUID(), "L1",
                "Câu chủ đề nằm ở đâu", null, 1, List.of(), List.of(
                new LessonContentResult.Block(UUID.randomUUID(), BlockType.TEXT, null, 1, "Mẹo", null, null, null,
                        List.of(kp)),
                new LessonContentResult.Block(UUID.randomUUID(), BlockType.ASSET, null, 2, null,
                        new LessonContentResult.Asset(UUID.randomUUID(), AssetType.PASSAGE, "A. Text", null, null, null),
                        null, null, List.of()),
                new LessonContentResult.Block(UUID.randomUUID(), BlockType.EXERCISE, LessonBlockKind.EXERCISE, 3, null, null, null, List.of(
                        new LessonContentResult.Question(UUID.randomUUID(), 1, "Complete ______.", null,
                                "{\"type\":\"FILL\",\"accepted\":[\"critics\"]}", "Đoạn D.", "Đọc câu thứ hai của đoạn D.", List.of(),
                                new LessonBlockKind.QuestionSpec("FILL", null, null, null, List.of()), null, questionId)),
                        List.of(kp))),
                Skill.READING));

        mockMvc.perform(get("/internal/learning-content/lessons/{id}", lessonId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.summary").value((Object) null))
                .andExpect(jsonPath("$.skill").value("READING"))
                .andExpect(jsonPath("$.blocks[0].textContent").value("Mẹo"))
                .andExpect(jsonPath("$.blocks[0].knowledgePointIds[0]").value(kp.toString()))
                .andExpect(jsonPath("$.blocks[1].knowledgePointIds").isEmpty())
                .andExpect(jsonPath("$.blocks[2].knowledgePointIds[0]").value(kp.toString()))
                .andExpect(jsonPath("$.blocks[0].asset").doesNotExist())
                .andExpect(jsonPath("$.blocks[0].questions").doesNotExist())
                .andExpect(jsonPath("$.blocks[0].blockKind").doesNotExist())
                .andExpect(jsonPath("$.blocks[2].blockKind").value("EXERCISE"))
                .andExpect(jsonPath("$.blocks[2].questions[0].spec").doesNotExist())
                .andExpect(jsonPath("$.blocks[2].questions[0].assets").doesNotExist())
                .andExpect(jsonPath("$.blocks[1].asset.assetType").value("PASSAGE"))
                .andExpect(jsonPath("$.blocks[1].asset.mediaReference").value((Object) null))
                .andExpect(jsonPath("$.blocks[2].textContent").doesNotExist())
                .andExpect(jsonPath("$.blocks[2].questions[0].options").value((Object) null))
                .andExpect(jsonPath("$.blocks[2].questions[0].answerSpec.type").value("FILL"))
                .andExpect(jsonPath("$.blocks[2].questions[0].answerSpec.accepted[0]").value("critics"))
                .andExpect(jsonPath("$.blocks[2].questions[0].hint").value("Đọc câu thứ hai của đoạn D."))
                .andExpect(jsonPath("$.blocks[2].questions[0].questionId").value(questionId.toString()));
    }

    @Test
    void packageVersionRulesAndOptionsAreJsonObjects() throws Exception {
        UUID versionId = UUID.randomUUID();
        UUID questionId = UUID.randomUUID();
        when(packageVersion.execute(versionId)).thenReturn(new PackageVersionContentResult(versionId,
                UUID.randomUUID(), PackageType.TOPIC_TEST, UUID.randomUUID(), "{}", List.of(
                new PackageVersionContentResult.Section(UUID.randomUUID(), "Street trees", Skill.READING, null, 1,
                        "A. City trees", null, List.of(new PackageVersionContentResult.Item(UUID.randomUUID(), 1,
                        "What is the passage mainly about?",
                        "[{\"optionKey\":\"A\",\"content\":\"x\",\"sortOrder\":1}]",
                        "{\"type\":\"CHOICE\",\"correct\":\"A\"}", "x", "Đọc câu đầu đoạn A.", 1.0,
                        null, List.of(new PackageVersionContentResult.KnowledgePointMapping(UUID.randomUUID(), 1.0)),
                        null, List.of(), questionId))))));

        mockMvc.perform(get("/internal/learning-content/package-versions/{id}", versionId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.packageType").value("TOPIC_TEST"))
                .andExpect(jsonPath("$.rules").isMap())
                .andExpect(jsonPath("$.sections[0].items[0].options[0].optionKey").value("A"))
                .andExpect(jsonPath("$.sections[0].items[0].answerSpec.correct").value("A"))
                .andExpect(jsonPath("$.sections[0].items[0].knowledgePointMappings[0].weight").value(1.0))
                .andExpect(jsonPath("$.sections[0].items[0].questionId").value(questionId.toString()));
    }

    @Test
    void unknownIdsAreNotFound() throws Exception {
        UUID id = UUID.randomUUID();
        when(lessonContent.execute(id, false)).thenThrow(new LessonNotFoundException(id));
        when(topicLessons.execute(id)).thenThrow(new TopicNotFoundException(id));

        mockMvc.perform(get("/internal/learning-content/lessons/{id}", id)).andExpect(status().isNotFound());
        mockMvc.perform(get("/internal/learning-content/topics/{id}/lessons", id)).andExpect(status().isNotFound());
    }

    @Test
    void practiceSetSearchValidatesItsInput() throws Exception {
        mockMvc.perform(post("/internal/learning-content/practice-sets/search")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"knowledgePointId\":\"%s\",\"limit\":11}".formatted(UUID.randomUUID())))
                .andExpect(status().isBadRequest());
        mockMvc.perform(post("/internal/learning-content/practice-sets/search")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isBadRequest());
        verify(search, never()).execute(any());
    }

    @Test
    void practiceSetSearchIncludesBandAndFeatureMetadata() throws Exception {
        UUID packageId = UUID.randomUUID();
        UUID versionId = UUID.randomUUID();
        UUID knowledgePointId = UUID.randomUUID();
        when(search.execute(any())).thenReturn(List.of(new PracticeSetResult(packageId, versionId, "PREMIUM-SET",
                4, 3, new BigDecimal("6.5"), "PREMIUM_CONTENT", 2)));

        mockMvc.perform(post("/internal/learning-content/practice-sets/search")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"knowledgePointId\":\"" + knowledgePointId + "\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].band").value(6.5))
                .andExpect(jsonPath("$[0].requiredFeatureKey").value("PREMIUM_CONTENT"))
                .andExpect(jsonPath("$[0].trapQuestionCount").value(2));
    }

    @Test
    void practiceSetSearchForwardsAnOptionalTrapCode() throws Exception {
        UUID knowledgePointId = UUID.randomUUID();
        mockMvc.perform(post("/internal/learning-content/practice-sets/search")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"knowledgePointId\":\"" + knowledgePointId
                                + "\",\"trapErrorCode\":\"TFNG_NG_AS_FALSE\"}"))
                .andExpect(status().isOk());
        org.mockito.ArgumentCaptor<com.ieltspath.content.application.command.SearchPracticeSetsCommand> command =
                org.mockito.ArgumentCaptor.forClass(
                        com.ieltspath.content.application.command.SearchPracticeSetsCommand.class);
        verify(search).execute(command.capture());
        org.assertj.core.api.Assertions.assertThat(command.getValue().trapErrorCode()).isEqualTo("TFNG_NG_AS_FALSE");
    }

    @Test
    void errorTypesTellWhetherTheModelMayPickThem() throws Exception {
        var wholeEssay = new com.ieltspath.content.domain.aggregate.ErrorType(UUID.randomUUID(), "T1_NO_OVERVIEW",
                "Thiếu overview", com.ieltspath.content.domain.vo.ErrorCategory.TASK, 3, null, null, "Viết overview.",
                com.ieltspath.content.domain.vo.ContentStatus.ACTIVE,
                com.ieltspath.content.domain.vo.ErrorReviewStatus.APPROVED, null, null, List.of("WRITING"), false,
                "The essay has no overview.", List.of("TASK_1"), false);
        var quotable = com.ieltspath.content.domain.aggregate.ErrorType.create("TENSE", "Tense",
                com.ieltspath.content.domain.vo.ErrorCategory.GRAMMAR, 1, null, "Use the right tense.");
        when(errorTypes.executeApprovedActive("WRITING")).thenReturn(List.of(wholeEssay, quotable));

        mockMvc.perform(get("/internal/learning-content/error-types").param("skill", "WRITING"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].code").value("T1_NO_OVERVIEW"))
                .andExpect(jsonPath("$[0].modelSelectable").value(false))
                .andExpect(jsonPath("$[1].code").value("TENSE"))
                .andExpect(jsonPath("$[1].modelSelectable").value(true));
    }
}
