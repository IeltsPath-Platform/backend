package com.ieltspath.content.application.port;

import com.ieltspath.content.domain.vo.PlacementPool;
import com.ieltspath.content.application.result.PlacementPackageResult;
import com.ieltspath.content.application.result.LessonContentResult;
import com.ieltspath.content.application.result.LessonPracticeSetResult;
import com.ieltspath.content.application.result.LessonPracticeSetsResult;
import com.ieltspath.content.application.result.LessonSummaryResult;
import com.ieltspath.content.application.result.PackageVersionContentResult;
import com.ieltspath.content.application.result.PracticeSetResult;
import com.ieltspath.content.application.result.TopicSequenceResult;
import com.ieltspath.content.application.result.TopicTestPackageResult;
import com.ieltspath.content.application.result.PackageQuestionSpec;
import com.ieltspath.content.application.result.KnowledgeTreeNodeResult;
import com.ieltspath.content.domain.vo.QuestionUsageConflict;
import com.ieltspath.content.domain.vo.QuestionPurpose;
import com.ieltspath.content.domain.vo.QuestionDifficulty;
import com.ieltspath.content.domain.vo.UnpublishedPackageQuestion;
import com.ieltspath.content.domain.vo.Skill;
import com.ieltspath.content.domain.vo.SkillMismatch;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/**
 * Read projections of the curriculum for the learning flow and author preview. Every method runs a fixed number of
 * queries, whatever the size of the result; {@link #packageVersionContent(UUID)} may include a draft version.
 *
 * <p>A practice set is <em>eligible</em> for a knowledge point when it is a published {@code PRACTICE_SET} whose
 * current version has at least {@code minQuestions} questions, at least one of them measuring the knowledge point,
 * and none of them used by a lesson or by any {@code TOPIC_TEST}, {@code COURSE_TEST}, {@code MOCK_TEST} or {@code PLACEMENT_TEST}
 * package. {@link #topicSequence} and
 * {@link #searchPracticeSets} share this rule.
 */
public interface LearningContentReader {

    com.ieltspath.content.application.result.ProgressMetadataResult progressMetadata(Collection<UUID> courseIds);

    /** Active topics in active courses, with a skill and published lesson, by skill, course band, topic order and id. */
    List<TopicSequenceResult> topicSequence(int minPracticeQuestions);

    default List<TopicSequenceResult> topicSequence(int minPracticeQuestions, boolean includeErrorTraps) {
        return topicSequence(minPracticeQuestions);
    }

    /** Ids of the active courses flagged free; none when the flag is not stored. */
    default java.util.Set<UUID> freeCourseIds() {
        return java.util.Set.of();
    }

    boolean activeTopicExists(UUID topicId);

    List<LessonSummaryResult> publishedLessons(UUID topicId);

    Optional<LessonContentResult> publishedLesson(UUID lessonId);

    boolean publishedLessonExists(UUID lessonId);

    boolean lessonExists(UUID lessonId);

    boolean topicExists(UUID topicId);

    boolean courseExists(UUID courseId);

    /** Published practice sets of the lesson, by code. */
    List<LessonPracticeSetResult> lessonPracticeSets(UUID lessonId);

    List<LessonPracticeSetResult> lessonPracticeSets(UUID lessonId, Optional<Skill> skill);

    /** Every published lesson of the topic in order, each with its published practice sets by code. */
    List<LessonPracticeSetsResult> topicPracticeSets(UUID topicId);

    /**
     * For each knowledge point, how many eligible practice sets are not in {@code excludePackageIds}. Unknown
     * knowledge points count zero.
     */
    Map<UUID, Integer> countEligiblePracticeSets(Collection<UUID> knowledgePointIds,
                                                 Collection<UUID> excludePackageIds, int minQuestions);

    /** With {@code shortWritingOnly}, only free-standing sets of a single short writing prompt are counted. */
    default Map<UUID, Integer> countEligiblePracticeSets(Collection<UUID> knowledgePointIds,
                                                         Collection<UUID> excludePackageIds, int minQuestions,
                                                         boolean shortWritingOnly) {
        return countEligiblePracticeSets(knowledgePointIds, excludePackageIds, minQuestions);
    }

    /** Whether a question of the package version has a skill outside the lesson's taught skills. */
    boolean packageVersionLeavesLessonSkills(UUID packageVersionId, UUID lessonId);

    /** The questions behind a true answer above, ordered by code. */
    default List<SkillMismatch> questionsOutsideLessonSkills(UUID packageVersionId, UUID lessonId) { return List.of(); }

    /**
     * Questions of this version used by any lesson or a published version of another {@code PRACTICE_SET},
     * {@code TOPIC_TEST}, {@code COURSE_TEST}, {@code MOCK_TEST} or {@code PLACEMENT_TEST} package, compared by question id across all
     * question versions. Versions of the same package are not conflicts. Loaded in one query.
     */
    List<QuestionUsageConflict> questionsUsedElsewhere(UUID packageVersionId);

    /** Lock this version's question rows in id order until transaction commit, before checking ownership. */
    void lockQuestionsForPublishing(UUID packageVersionId);

    /** Questions in the package version whose versions are not published, read after locking the question rows. */
    default List<UnpublishedPackageQuestion> unpublishedQuestions(UUID packageVersionId) { return List.of(); }

    /** Codes of the questions in this version whose purpose differs from the required package purpose. */
    List<String> questionsWithWrongPurpose(UUID packageVersionId, QuestionPurpose requiredPurpose);

    List<TopicTestPackageResult> publishedTestPackages(UUID topicId);

    /** Published course final tests with their current published version, ordered by package id. */
    List<TopicTestPackageResult> courseTestPackages(UUID courseId);

    /** Published placement tests with their current published version, ordered by package id. */
    List<PlacementPackageResult> placementTestPackages(PlacementPool pool);

    /** Published mock exams with their current published version, ordered by code. */
    default List<com.ieltspath.content.application.result.MockPackageResult> mockTestPackages() { return List.of(); }

    /** All question versions of a package version, including drafts, loaded in one query for publish validation. */
    List<PackageQuestionSpec> packageQuestionSpecs(UUID packageVersionId);

    /**
     * Eligible practice sets: those of {@code preferredLessonId} first when it is given, then most matching
     * questions, then by package id.
     */
    List<PracticeSetResult> searchPracticeSets(UUID knowledgePointId, Collection<UUID> excludePackageIds,
                                               int minQuestions, int limit, UUID preferredLessonId);

    default List<PracticeSetResult> searchPracticeSets(UUID knowledgePointId, Collection<UUID> excludePackageIds,
                                                       int minQuestions, int limit, UUID preferredLessonId,
                                                       String trapErrorCode) {
        return searchPracticeSets(knowledgePointId, excludePackageIds, minQuestions, limit, preferredLessonId);
    }

    /** With {@code shortWritingOnly}, only free-standing sets of a single short writing prompt are returned. */
    default List<PracticeSetResult> searchPracticeSets(UUID knowledgePointId, Collection<UUID> excludePackageIds,
                                                       int minQuestions, int limit, UUID preferredLessonId,
                                                       String trapErrorCode, boolean shortWritingOnly) {
        return searchPracticeSets(knowledgePointId, excludePackageIds, minQuestions, limit, preferredLessonId,
                trapErrorCode);
    }

    Optional<PackageVersionContentResult> publishedPackageVersion(UUID packageVersionId);

    /** Package version content for author preview, including draft versions. */
    Optional<PackageVersionContentResult> packageVersionContent(UUID packageVersionId);

    default List<String> practiceTestPublishIssues(UUID packageVersionId) { return List.of(); }

    /** The given question versions that a lesson, practice set, final test, mock test or placement test uses. */
    Set<UUID> questionVersionsReservedForLearning(Collection<UUID> questionVersionIds);

    List<KnowledgeTreeNodeResult> knowledgeTreeNodes(UUID courseId, Skill skill, boolean includeInactive);

    /** Active knowledge points mapped to their active, direct prerequisites; unknown and inactive ids are omitted. */
    Map<UUID, List<UUID>> activeKnowledgePrerequisites(Collection<UUID> ids);

    /** Question versions with a classified difficulty; unknown and unclassified ids are omitted. */
    Map<UUID, QuestionDifficulty> questionDifficulties(Collection<UUID> questionVersionIds);
}
