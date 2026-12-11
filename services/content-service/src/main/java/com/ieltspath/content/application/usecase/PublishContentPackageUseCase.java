package com.ieltspath.content.application.usecase;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import com.ieltspath.content.application.command.PublishContentPackageCommand;
import com.ieltspath.content.application.port.LearningContentReader;
import com.ieltspath.content.application.result.ContentPackageResult;
import com.ieltspath.content.domain.exception.InvalidPackageLessonException;
import com.ieltspath.content.domain.aggregate.ContentPackage;
import com.ieltspath.content.domain.entity.ContentPackageVersion;
import com.ieltspath.content.domain.exception.ContentPackageNotFoundException;
import com.ieltspath.content.domain.exception.InvalidContentStateException;
import com.ieltspath.content.domain.exception.QuestionAlreadyUsedException;
import com.ieltspath.content.domain.exception.QuestionPurposeMismatchException;
import com.ieltspath.content.domain.exception.QuestionNotPublishedException;
import com.ieltspath.content.domain.repository.ContentPackageRepository;
import com.ieltspath.content.domain.vo.QuestionUsageConflict;
import com.ieltspath.content.domain.vo.QuestionPurpose;
import com.ieltspath.content.domain.vo.PackageType;
import com.ieltspath.content.domain.vo.QuestionType;
import com.ieltspath.content.domain.vo.Skill;
import com.ieltspath.content.domain.vo.TestSource;
import com.ieltspath.content.domain.vo.LessonBlockKind;
import com.ieltspath.content.application.result.PackageQuestionSpec;
import com.ieltspath.content.application.service.ShortWritingSpec;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;
import java.util.regex.Pattern;

@Service
@Transactional
public class PublishContentPackageUseCase {
    private static final ObjectMapper JSON = new ObjectMapper();
    private static final Pattern WHITESPACE = Pattern.compile("\\s+", Pattern.UNICODE_CHARACTER_CLASS);

    private final ContentPackageRepository contentPackageRepository;
    private final LearningContentReader lessons;

    public PublishContentPackageUseCase(ContentPackageRepository contentPackageRepository,
                                        LearningContentReader lessons) {
        this.contentPackageRepository = contentPackageRepository;
        this.lessons = lessons;
    }

    public ContentPackageResult execute(PublishContentPackageCommand command) {
        ContentPackage pkg = loadPackage(command.packageId());
        ContentPackageVersion targetVersion = targetVersion(pkg, command.versionId());
        validate(pkg, targetVersion);

        targetVersion.publish(command.publishedBy());
        pkg.publishVersion(targetVersion.getId());

        return ContentPackageResult.of(contentPackageRepository.save(pkg));
    }

    /** Run the same checks as publish without changing or saving the version. */
    public void validateForPublish(UUID packageId, UUID versionId) {
        ContentPackage pkg = loadPackage(packageId);
        validate(pkg, targetVersion(pkg, versionId));
    }

    private ContentPackage loadPackage(UUID packageId) {
        return contentPackageRepository.findById(packageId)
                .orElseThrow(() -> new ContentPackageNotFoundException(packageId));
    }

    private static ContentPackageVersion targetVersion(ContentPackage pkg, UUID versionId) {
        return pkg.getVersions().stream()
                .filter(v -> v.getId().equals(versionId))
                .findFirst()
                .orElseThrow(() -> new InvalidContentStateException(
                        "Phiên bản " + versionId + " không thuộc gói " + pkg.getId()));
    }

    private void validate(ContentPackage pkg, ContentPackageVersion targetVersion) {

        if (pkg.getPackageType() == PackageType.PLACEMENT_TEST && pkg.getPlacementPool() == null) {
            throw InvalidContentStateException.placementPoolRequired();
        }

        // A lesson's Practice measures only skills taught by that lesson.
        if (pkg.getLessonId() != null
                && lessons.packageVersionLeavesLessonSkills(targetVersion.getId(), pkg.getLessonId())) {
            throw new InvalidPackageLessonException("Mọi câu hỏi trong bộ luyện tập của bài học phải thuộc "
                    + "các kỹ năng mà bài học dạy");
        }

        if (pkg.getPackageType() == PackageType.PRACTICE_TEST) {
            // No source means an internal test (a course checkpoint); a source that is present must be a supported one.
            if (pkg.getSourceCode() != null) {
                try {
                    TestSource.valueOf(pkg.getSourceCode());
                } catch (RuntimeException invalidSource) {
                    throw new InvalidContentStateException("Bài kiểm tra luyện tập cần nguồn đề được hỗ trợ");
                }
            }
            List<String> issues = lessons.practiceTestPublishIssues(targetVersion.getId());
            if (!issues.isEmpty()) throw new InvalidContentStateException(String.join("; ", issues));
        }

        switch (pkg.getPackageType()) {
            case PRACTICE_SET, TOPIC_TEST, COURSE_TEST, MOCK_TEST, PLACEMENT_TEST, PRACTICE_TEST -> {
                lessons.lockQuestionsForPublishing(targetVersion.getId());
                List<com.ieltspath.content.domain.vo.UnpublishedPackageQuestion> unpublished =
                        lessons.unpublishedQuestions(targetVersion.getId());
                if (!unpublished.isEmpty()) throw new QuestionNotPublishedException(unpublished);
                List<QuestionUsageConflict> conflicts = lessons.questionsUsedElsewhere(targetVersion.getId());
                if (!conflicts.isEmpty()) {
                    throw new QuestionAlreadyUsedException(conflicts);
                }
                QuestionPurpose requiredPurpose = switch (pkg.getPackageType()) {
                    case MOCK_TEST, PRACTICE_TEST -> QuestionPurpose.EXAM;
                    case PLACEMENT_TEST -> QuestionPurpose.PLACEMENT;
                    default -> QuestionPurpose.LEARNING;
                };
                List<UUID> wrongPurpose = lessons.questionsWithWrongPurpose(targetVersion.getId(), requiredPurpose);
                if (!wrongPurpose.isEmpty()) {
                    throw new QuestionPurposeMismatchException(requiredPurpose, wrongPurpose);
                }
            }
            default -> { }
        }

        if (pkg.getPackageType() == PackageType.MOCK_TEST) {
            var content = lessons.packageVersionContent(targetVersion.getId())
                    .orElseThrow(() -> new InvalidContentStateException("Không đọc được nội dung đề thi thử"));
            List<String> issues = MockTestPublishRules.issues(content);
            if (!issues.isEmpty()) throw new InvalidContentStateException(String.join("; ", issues));
        }

        if (pkg.getPackageType() == PackageType.PRACTICE_SET || pkg.getPackageType() == PackageType.TOPIC_TEST
                || pkg.getPackageType() == PackageType.COURSE_TEST) {
            var questions = lessons.packageQuestionSpecs(targetVersion.getId());
            if (pkg.getPackageType() == PackageType.PRACTICE_SET && questions.isEmpty()) {
                throw InvalidContentStateException.emptyPracticeSet();
            }
            for (var question : questions) {
                JsonNode spec = parseSpec(question.answerSpecJson());
                if (pkg.getPackageType() != PackageType.PRACTICE_SET && ShortWritingSpec.isShort(spec)) {
                    throw shortWritingOnlyInPracticeSets();
                }
                if ((question.questionType() == QuestionType.ESSAY
                        || LessonBlockKind.ESSAY_SPEC_TYPE.equals(spec.path("type").asText())) && !validEssay(question, spec)) {
                    throw new InvalidContentStateException("Bài viết cần band đạt từ 0 đến 9, bước 0.5");
                }
            }
            if (pkg.getPackageType() == PackageType.COURSE_TEST
                    && (questions.isEmpty() || questions.stream().anyMatch(question -> !gradableQuestion(question)))) {
                throw new InvalidContentStateException("Đề cuối khóa cần câu hỏi Reading hoặc Listening chấm tự động được, hoặc bài viết có band đạt");
            }
        }
        if (pkg.getPackageType() == PackageType.PRACTICE_TEST) {
            var questions = lessons.packageQuestionSpecs(targetVersion.getId());
            if (questions.stream().anyMatch(question -> ShortWritingSpec.isShort(parseSpec(question.answerSpecJson())))) {
                throw shortWritingOnlyInPracticeSets();
            }
            if (questions.isEmpty() || questions.stream().anyMatch(question -> !gradableQuestion(question))) {
                throw new InvalidContentStateException(
                        "Bài kiểm tra luyện tập cần câu hỏi Reading hoặc Listening chấm tự động được, hoặc bài viết có band đạt");
            }
        }

    }

    /** Tests are graded by Assessment's essay path, which has no checklist: a short answer can only be set as practice. */
    private static InvalidContentStateException shortWritingOnlyInPracticeSets() {
        return new InvalidContentStateException(
                "Câu viết ngắn chỉ dùng được trong bộ luyện tập (practice set), không dùng được trong bài kiểm tra");
    }

    private static JsonNode parseSpec(String raw) {
        try {
            JsonNode spec = raw == null ? null : JSON.readTree(raw);
            return spec == null ? JSON.nullNode() : spec;
        } catch (JsonProcessingException ex) {
            return JSON.nullNode();
        }
    }

    private static boolean validEssay(PackageQuestionSpec question, JsonNode spec) {
        if (question.skill() != Skill.WRITING || question.questionType() != QuestionType.ESSAY
                || !LessonBlockKind.ESSAY_SPEC_TYPE.equals(spec.path("type").asText())) return false;
        // A short writing prompt is judged against a checklist and has no pass band.
        if (ShortWritingSpec.isShort(spec)) return ShortWritingSpec.valid(spec, null);
        if (!spec.path("passBand").isNumber()) return false;
        var band = spec.path("passBand").decimalValue();
        return band.signum() >= 0 && band.compareTo(java.math.BigDecimal.valueOf(9)) <= 0
                && band.remainder(new java.math.BigDecimal("0.5")).signum() == 0;
    }

    /** A Writing essay with a valid passBand, or an auto-gradable Reading or Listening question. */
    private static boolean gradableQuestion(PackageQuestionSpec question) {
        if (question.skill() == Skill.WRITING) return validEssay(question, parseSpec(question.answerSpecJson()));
        return (question.skill() == Skill.READING || question.skill() == Skill.LISTENING)
                && question.questionType() != QuestionType.ESSAY && question.questionType() != QuestionType.SPEAKING
                && autoGradable(question.answerSpecJson());
    }

    static boolean autoGradable(String answerSpecJson) {
        if (answerSpecJson == null) return false;
        try {
            JsonNode spec = JSON.readTree(answerSpecJson);
            if (spec == null || !spec.isObject()) return false;
            String type = spec.has("type") ? spec.path("type").asText() : "CHOICE";
            if ("CHOICE".equals(type)) {
                JsonNode correct = spec.path("correct");
                return correct.isTextual() && !correct.textValue().isBlank();
            }
            if ("FILL".equals(type)) {
                JsonNode accepted = spec.path("accepted");
                if (!accepted.isArray() || accepted.isEmpty()) return false;
                for (JsonNode value : accepted) {
                    if (!value.isTextual() || WHITESPACE.matcher(value.textValue()).replaceAll(" ").trim().isEmpty()) return false;
                }
                return true;
            }
            return false;
        } catch (JsonProcessingException ex) {
            return false;
        }
    }
}
