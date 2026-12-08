package com.ieltspath.content.api.controller;

import com.ieltspath.content.api.dto.internal.PlacementPackageResponse;
import com.ieltspath.content.domain.vo.PlacementPool;
import com.ieltspath.content.api.dto.internal.LessonContentResponse;
import com.ieltspath.content.api.dto.internal.KnowledgePointPrerequisitesRequest;
import com.ieltspath.content.api.dto.internal.PracticeSetSkillFilter;
import com.ieltspath.content.api.dto.internal.LessonPracticeSetResponse;
import com.ieltspath.content.api.dto.internal.PracticeSetAvailabilityRequest;
import com.ieltspath.content.api.dto.internal.PracticeSetAvailabilityResponse;
import com.ieltspath.content.api.dto.internal.TopicPracticeSetsResponse;
import com.ieltspath.content.api.dto.internal.LessonSummaryResponse;
import com.ieltspath.content.api.dto.internal.PackageVersionContentResponse;
import com.ieltspath.content.api.dto.internal.PracticeSetResponse;
import com.ieltspath.content.api.dto.internal.PracticeSetSearchRequest;
import com.ieltspath.content.api.dto.internal.PracticeTestKeysRequest;
import com.ieltspath.content.api.dto.internal.PracticeTestKeysResponse;
import com.ieltspath.content.api.dto.internal.TopicSequenceResponse;
import com.ieltspath.content.api.dto.internal.TopicTestPackageResponse;
import com.ieltspath.content.application.command.CountPracticeSetsCommand;
import com.ieltspath.content.application.command.SearchPracticeSetsCommand;
import com.ieltspath.content.application.usecase.CountAvailablePracticeSetsUseCase;
import com.ieltspath.content.application.usecase.GetActiveKnowledgePrerequisitesUseCase;
import com.ieltspath.content.application.usecase.GetFreeCourseIdsUseCase;
import com.ieltspath.content.domain.vo.MediaReferencePolicy;
import com.ieltspath.content.application.usecase.GetLessonPracticeSetsUseCase;
import com.ieltspath.content.application.usecase.GetTopicPracticeSetsUseCase;
import com.ieltspath.content.application.usecase.GetLessonContentUseCase;
import com.ieltspath.content.application.usecase.GetPackageVersionContentUseCase;
import com.ieltspath.content.application.usecase.GetTopicLessonsUseCase;
import com.ieltspath.content.application.usecase.GetTopicSequenceUseCase;
import com.ieltspath.content.application.usecase.GetTopicTestPackagesUseCase;
import com.ieltspath.content.application.usecase.GetCourseTestPackagesUseCase;
import com.ieltspath.content.application.usecase.GetPlacementTestPackagesUseCase;
import com.ieltspath.content.application.usecase.ListErrorTypesUseCase;
import com.ieltspath.content.application.usecase.ResolvePracticeTestKeysUseCase;
import com.ieltspath.content.application.usecase.SearchPracticeSetsUseCase;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Service-facing curriculum reads for the learning flow (AI Learning and Assessment). Responses include answer specs;
 * the gateway denies {@code /internal/**} to clients.
 */
@RestController
@RequestMapping("/internal/learning-content")
@RequiredArgsConstructor
public class InternalLearningContentController {
    private final GetTopicSequenceUseCase getTopicSequence;
    private final GetFreeCourseIdsUseCase getFreeCourseIds;
    private final GetTopicLessonsUseCase getTopicLessons;
    private final GetLessonContentUseCase getLessonContent;
    private final GetTopicTestPackagesUseCase getTopicTestPackages;
    private final SearchPracticeSetsUseCase searchPracticeSets;
    private final GetPackageVersionContentUseCase getPackageVersionContent;
    private final GetLessonPracticeSetsUseCase getLessonPracticeSets;
    private final GetTopicPracticeSetsUseCase getTopicPracticeSets;
    private final CountAvailablePracticeSetsUseCase countAvailablePracticeSets;
    private final GetCourseTestPackagesUseCase getCourseTestPackages;
    private final GetPlacementTestPackagesUseCase getPlacementTestPackages;
    private final com.ieltspath.content.application.usecase.GetMockTestPackagesUseCase getMockTestPackages;
    private final ListErrorTypesUseCase listErrorTypes;
    private final GetActiveKnowledgePrerequisitesUseCase getActiveKnowledgePrerequisites;
    private final ResolvePracticeTestKeysUseCase resolvePracticeTestKeys;
    private final MediaReferencePolicy mediaPolicy;

    @PostMapping("/knowledge-points/prerequisites")
    public Map<UUID, List<UUID>> knowledgePointPrerequisites(
            @Valid @RequestBody KnowledgePointPrerequisitesRequest request) {
        return getActiveKnowledgePrerequisites.execute(request.ids());
    }

    /**
     * Published placement exams. Without {@code pool} only the full-length pool ({@code BAND_5_9}) is returned: a
     * Learning instance that still takes the first exam of the list (the single exam it was written for) must never be
     * handed a shortened exam during a release or a rollback. {@code pool=ALL} returns every pool, each with its pool;
     * any other value must be a pool name.
     */
    @GetMapping("/placement-packages")
    public List<PlacementPackageResponse> placementPackages(@RequestParam(value = "pool", required = false) String pool) {
        return getPlacementTestPackages.execute(poolFilter(pool)).stream().map(PlacementPackageResponse::from).toList();
    }

    /** Published mock exams, each with its current published version and whether it is Premium-tagged. */
    @GetMapping("/mock-packages")
    public List<com.ieltspath.content.api.dto.internal.MockPackageResponse> mockPackages() {
        return getMockTestPackages.execute().stream()
                .map(com.ieltspath.content.api.dto.internal.MockPackageResponse::from).toList();
    }

    /** An unknown pool name throws {@link IllegalArgumentException}, which the exception handler maps to 400. */
    private static PlacementPool poolFilter(String value) {
        if (value == null || value.isBlank()) return PlacementPool.BAND_5_9;
        return "ALL".equals(value) ? null : PlacementPool.valueOf(value);
    }

    /**
     * Approved active error types. {@code skill} (READING, LISTENING, WRITING or SPEAKING) limits the list to the codes
     * that apply to it; without it every approved code is returned, as before.
     */
    @GetMapping("/error-types")
    public List<ActiveErrorTypeResponse> errorTypes(@RequestParam(value = "skill", required = false) String skill) {
        if (skill != null && !Set.of("READING", "LISTENING", "WRITING", "SPEAKING").contains(skill)) {
            throw new IllegalArgumentException("INVALID_SKILL");
        }
        var errorTypes = skill == null ? listErrorTypes.executeApprovedActive() : listErrorTypes.executeApprovedActive(skill);
        return errorTypes.stream().map(ActiveErrorTypeResponse::from).toList();
    }

    /**
     * {@code modelDefinition} is null when the code has none; an empty {@code writingTasks} means both Writing tasks.
     * {@code modelSelectable} is false for a code a grader must not offer the model (it describes the whole essay).
     */
    public record ActiveErrorTypeResponse(String code, String name, String category, int severity, String fixHint,
                                          UUID knowledgePointId, List<String> skills, boolean fallback,
                                          String modelDefinition, List<String> writingTasks, boolean modelSelectable) {
        static ActiveErrorTypeResponse from(com.ieltspath.content.domain.aggregate.ErrorType errorType) {
            return new ActiveErrorTypeResponse(errorType.getCode(), errorType.getName(),
                    errorType.getCategory().name(), errorType.getSeverity(), errorType.getFixHint(),
                    errorType.getKnowledgePointId(), errorType.getSkills(), errorType.isFallback(),
                    errorType.getModelDefinition(), errorType.getWritingTasks(), errorType.isModelSelectable());
        }
    }

    /**
     * Every active error type, reviewed or not, with its review status. Graders may record these codes; a learner is
     * shown a code and its fix hint only once it is approved (see {@code /error-types}).
     */
    @GetMapping("/error-types/staff")
    public List<StaffErrorTypeResponse> staffErrorTypes() {
        return listErrorTypes.executeActive().stream().map(StaffErrorTypeResponse::from).toList();
    }

    public record StaffErrorTypeResponse(String code, String name, String category, int severity, String fixHint,
                                         String reviewStatus) {
        static StaffErrorTypeResponse from(com.ieltspath.content.domain.aggregate.ErrorType errorType) {
            return new StaffErrorTypeResponse(errorType.getCode(), errorType.getName(),
                    errorType.getCategory().name(), errorType.getSeverity(), errorType.getFixHint(),
                    errorType.getReviewStatus().name());
        }
    }

    @GetMapping("/courses/{id}/test-packages")
    public List<TopicTestPackageResponse> courseTestPackages(@PathVariable("id") UUID courseId) {
        return getCourseTestPackages.execute(courseId).stream().map(TopicTestPackageResponse::from).toList();
    }

    @GetMapping("/courses/free")
    public List<UUID> freeCourseIds() {
        return List.copyOf(getFreeCourseIds.execute());
    }

    @GetMapping("/topic-sequence")
    public List<TopicSequenceResponse> topicSequence(
            @RequestParam(value = "includeErrorTraps", defaultValue = "false") boolean includeErrorTraps) {
        return getTopicSequence.execute(includeErrorTraps).stream()
                .map(result -> TopicSequenceResponse.from(result, mediaPolicy)).toList();
    }

    @GetMapping("/topics/{id}/lessons")
    public List<LessonSummaryResponse> topicLessons(@PathVariable("id") UUID topicId) {
        return getTopicLessons.execute(topicId).stream().map(LessonSummaryResponse::from).toList();
    }

    @GetMapping("/lessons/{id}")
    public LessonContentResponse lesson(@PathVariable("id") UUID lessonId,
                                        @RequestParam(value = "signedAudio", defaultValue = "false") boolean signedAudio) {
        return LessonContentResponse.from(getLessonContent.execute(lessonId, signedAudio));
    }

    @GetMapping("/lessons/{id}/access")
    public LessonSummaryResponse lessonAccess(@PathVariable("id") UUID lessonId) {
        var lesson = getLessonContent.accessSummary(lessonId);
        return new LessonSummaryResponse(lesson.lessonId(), lesson.topicId(), lesson.code(), lesson.title(),
                lesson.summary(), lesson.sortOrder(), lesson.knowledgePointIds(), List.of(), lesson.skills(), null,
                lesson.courseId(), lesson.skill(), lesson.skillPosition());
    }

    @GetMapping("/topics/{id}/test-packages")
    public List<TopicTestPackageResponse> topicTestPackages(@PathVariable("id") UUID topicId) {
        return getTopicTestPackages.execute(topicId).stream().map(TopicTestPackageResponse::from).toList();
    }

    @PostMapping("/practice-sets/search")
    public List<PracticeSetResponse> searchPracticeSets(@Valid @RequestBody PracticeSetSearchRequest request) {
        return searchPracticeSets.execute(new SearchPracticeSetsCommand(request.knowledgePointId(),
                        request.excludePackageIds(), request.minQuestions(), request.limit(),
                        request.preferredLessonId(), request.trapErrorCode(), request.shortWritingOnly()))
                .stream().map(PracticeSetResponse::from).toList();
    }

    @GetMapping("/lessons/{id}/practice-sets")
    public List<LessonPracticeSetResponse> lessonPracticeSets(@PathVariable("id") UUID lessonId,
                                                            @RequestParam(value = "skill", required = false) String value) {
        var skill = PracticeSetSkillFilter.parse(value);
        var sets = skill.isEmpty() ? getLessonPracticeSets.execute(lessonId)
                : getLessonPracticeSets.execute(lessonId, skill);
        return sets.stream().map(LessonPracticeSetResponse::from).toList();
    }

    @GetMapping("/topics/{id}/practice-sets")
    public TopicPracticeSetsResponse topicPracticeSets(@PathVariable("id") UUID topicId) {
        return TopicPracticeSetsResponse.from(getTopicPracticeSets.execute(topicId));
    }

    @PostMapping("/practice-sets/availability")
    public PracticeSetAvailabilityResponse practiceSetAvailability(
            @Valid @RequestBody PracticeSetAvailabilityRequest request) {
        return new PracticeSetAvailabilityResponse(countAvailablePracticeSets.execute(new CountPracticeSetsCommand(
                request.knowledgePointIds(), request.excludePackageIds(), request.minQuestions(),
                request.shortWritingOnly())));
    }

    /**
     * The practice test (package and part) behind package versions and Writing questions, so the learning flow can say
     * which tests of the catalog a learner has done. Ids that match no practice test are left out.
     */
    @PostMapping("/practice-test-keys")
    public PracticeTestKeysResponse practiceTestKeys(@Valid @RequestBody PracticeTestKeysRequest request) {
        return PracticeTestKeysResponse.from(resolvePracticeTestKeys.execute(request.packageVersionIds(),
                request.questionVersionIds()));
    }

    @GetMapping("/package-versions/{id}")
    public PackageVersionContentResponse packageVersion(@PathVariable("id") UUID packageVersionId) {
        return PackageVersionContentResponse.from(getPackageVersionContent.execute(packageVersionId));
    }
}
