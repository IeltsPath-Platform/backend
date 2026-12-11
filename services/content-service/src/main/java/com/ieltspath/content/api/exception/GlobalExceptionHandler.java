package com.ieltspath.content.api.exception;

import com.ieltspath.commonsecurity.error.VietnameseErrorMessages;
import com.ieltspath.commonstorage.StorageException;
import com.ieltspath.commonstorage.UploadRejectedException;
import com.ieltspath.content.domain.exception.*;
import com.ieltspath.content.application.exception.VocabularyServiceUnavailableException;
import com.ieltspath.content.application.exception.SectionDraftException;
import com.ieltspath.content.application.exception.EntitlementUnavailableException;
import com.ieltspath.content.application.exception.PremiumRequiredException;
import jakarta.servlet.http.HttpServletRequest;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.servlet.NoHandlerFoundException;
import org.springframework.web.servlet.resource.NoResourceFoundException;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.multipart.support.MissingServletRequestPartException;
import org.springframework.web.context.request.async.AsyncRequestNotUsableException;

import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.Map;

@RestControllerAdvice
public class GlobalExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);
    private static final String PUBLISHED_VERSION_LOCK_MESSAGE = "published_version_content_locked";

    /** The client left before the response was written (reload, navigation, abort): there is nobody to answer. */
    @ExceptionHandler(AsyncRequestNotUsableException.class)
    void handleClientAbort(HttpServletRequest request) {
        log.debug("Client disconnected before response completed path={}", request.getRequestURI());
    }

    @ExceptionHandler(PremiumRequiredException.class)
    public ResponseEntity<ErrorResponse> premiumRequired(PremiumRequiredException ex, HttpServletRequest request) {
        return buildResponse(HttpStatus.FORBIDDEN, ex.getMessage(), request.getRequestURI(),
                Map.of("code", "PREMIUM_REQUIRED"));
    }

    @ExceptionHandler(EntitlementUnavailableException.class)
    public ResponseEntity<ErrorResponse> entitlementUnavailable(EntitlementUnavailableException ex,
                                                                  HttpServletRequest request) {
        return buildResponse(HttpStatus.SERVICE_UNAVAILABLE, ex.getMessage(), request.getRequestURI(),
                Map.of("code", "ENTITLEMENT_UNAVAILABLE"));
    }

    @ExceptionHandler({
            TopicNotFoundException.class,
            CourseNotFoundException.class,
            KnowledgePointNotFoundException.class,
            ErrorTypeNotFoundException.class,
            ContentPackageNotFoundException.class,
            QuestionNotFoundException.class,
            QuestionVersionNotFoundException.class,
            AssetNotFoundException.class,
            ReadingPassageNotFoundException.class,
            LessonNotFoundException.class,
            LessonResourceNotFoundException.class,
            PackageVersionNotFoundException.class,
            ContentSectionNotFoundException.class,
            SectionQuestionNotFoundException.class,
            AiDraftNotFoundException.class,
            com.ieltspath.content.domain.exception.CourseImportDraftNotFoundException.class,
            DraftItemNotFoundException.class,
            RubricNotFoundException.class
    })
    public ResponseEntity<ErrorResponse> handleNotFoundException(ContentDomainException ex, HttpServletRequest request) {
        log.warn("Resource not found: {}", ex.getMessage());
        return buildResponse(HttpStatus.NOT_FOUND, ex.getMessage(), request.getRequestURI(), null);
    }

    @ExceptionHandler({
            DuplicateCodeException.class,
            InvalidContentStateException.class,
            InvalidErrorTypeException.class,
            IllegalArgumentException.class
    })
    public ResponseEntity<ErrorResponse> handleBadRequestException(Exception ex, HttpServletRequest request) {
        log.warn("Bad request: {}", ex.getMessage());
        String code = ex instanceof InvalidErrorTypeException errorType ? errorType.getCode()
                : ex instanceof InvalidContentStateException state ? state.getCode() : null;
        Map<String, Object> details = code == null ? null : Map.of("code", code);
        if (InvalidContentStateException.CODE_LOCKED.equals(code)) {
            return buildResponse(HttpStatus.CONFLICT, ex.getMessage(), request.getRequestURI(), details);
        }
        return buildResponse(HttpStatus.BAD_REQUEST, ex.getMessage(), request.getRequestURI(), details);
    }

    @ExceptionHandler(QuestionAlreadyInVersionException.class)
    public ResponseEntity<ErrorResponse> handleQuestionAlreadyInVersion(QuestionAlreadyInVersionException ex,
                                                                        HttpServletRequest request) {
        return buildResponse(HttpStatus.CONFLICT, ex.getMessage(), request.getRequestURI(),
                Map.of("code", "QUESTION_ALREADY_IN_VERSION"));
    }

    @ExceptionHandler(DataIntegrityViolationException.class)
    public ResponseEntity<ErrorResponse> handleDataIntegrityViolation(DataIntegrityViolationException ex,
                                                                       HttpServletRequest request) {
        for (Throwable cause = ex; cause != null; cause = cause.getCause()) {
            if (cause instanceof org.hibernate.exception.ConstraintViolationException violation
                    && "uq_question_versions".equals(violation.getConstraintName())) {
                return handleQuestionVersionConflict(new QuestionVersionConflictException(), request);
            }
        }
        if (hasCauseMessage(ex, PUBLISHED_VERSION_LOCK_MESSAGE)) {
            return buildResponse(HttpStatus.CONFLICT,
                    "Không thể chỉnh sửa nội dung của phiên bản đã xuất bản", request.getRequestURI(),
                    Map.of("code", "PUBLISHED_VERSION_LOCKED"));
        }
        return handleGenericException(ex, request);
    }

    @ExceptionHandler(QuestionVersionConflictException.class)
    public ResponseEntity<ErrorResponse> handleQuestionVersionConflict(QuestionVersionConflictException ex,
                                                                       HttpServletRequest request) {
        return buildResponse(HttpStatus.CONFLICT, ex.getMessage(), request.getRequestURI(),
                Map.of("code", "QUESTION_VERSION_CONFLICT"));
    }

    private static boolean hasCauseMessage(Throwable exception, String expectedMessage) {
        for (Throwable cause = exception; cause != null; cause = cause.getCause()) {
            if (cause.getMessage() != null && cause.getMessage().contains(expectedMessage)) return true;
        }
        return false;
    }

    @ExceptionHandler(TopicSortOrderTakenException.class)
    public ResponseEntity<ErrorResponse> handleTopicSortOrderTaken(TopicSortOrderTakenException ex,
                                                                   HttpServletRequest request) {
        return buildResponse(HttpStatus.CONFLICT, ex.getMessage(), request.getRequestURI(),
                Map.of("code", "SORT_ORDER_TAKEN"));
    }

    @ExceptionHandler(AiQuotaExceededException.class)
    public ResponseEntity<ErrorResponse> handleAiQuotaExceeded(AiQuotaExceededException ex,
                                                               HttpServletRequest request) {
        return buildResponse(HttpStatus.TOO_MANY_REQUESTS, ex.getMessage(), request.getRequestURI(),
                Map.of("code", "AI_QUOTA_EXCEEDED"));
    }

    @ExceptionHandler(SectionDraftOpenException.class)
    public ResponseEntity<ErrorResponse> handleSectionDraftOpen(SectionDraftOpenException ex,
                                                                 HttpServletRequest request) {
        return buildResponse(HttpStatus.CONFLICT, ex.getMessage(), request.getRequestURI(),
                Map.of("code", "SECTION_DRAFT_OPEN", "draftId", ex.draftId()));
    }

    @ExceptionHandler(SectionDraftException.class)
    public ResponseEntity<ErrorResponse> handleSectionDraft(SectionDraftException ex, HttpServletRequest request) {
        Map<String, Object> details = new HashMap<>(ex.details());
        details.put("code", ex.code());
        return buildResponse(statusOf(ex.kind()), ex.getMessage(), request.getRequestURI(), details);
    }

    private static HttpStatus statusOf(SectionDraftException.Kind kind) {
        return switch (kind) {
            case INVALID -> HttpStatus.BAD_REQUEST;
            case CONFLICT -> HttpStatus.CONFLICT;
            case REJECTED -> HttpStatus.UNPROCESSABLE_ENTITY;
        };
    }

    @ExceptionHandler(DuplicateImportRefException.class)
    public ResponseEntity<ErrorResponse> handleDuplicateImportRef(DuplicateImportRefException ex,
                                                                  HttpServletRequest request) {
        return buildResponse(HttpStatus.CONFLICT, ex.getMessage(), request.getRequestURI(),
                Map.of("code", "IMPORT_REF_CONFLICT"));
    }

    @ExceptionHandler(com.ieltspath.content.domain.exception.PlacementPoolLockedException.class)
    public ResponseEntity<ErrorResponse> handlePlacementPoolLocked(
            com.ieltspath.content.domain.exception.PlacementPoolLockedException ex, HttpServletRequest request) {
        return buildResponse(HttpStatus.CONFLICT, ex.getMessage(), request.getRequestURI(),
                Map.of("code", "PLACEMENT_POOL_LOCKED"));
    }

    @ExceptionHandler(com.ieltspath.content.domain.exception.PlacementPoolLastPublishedException.class)
    public ResponseEntity<ErrorResponse> handlePlacementPoolLastPublished(
            com.ieltspath.content.domain.exception.PlacementPoolLastPublishedException ex, HttpServletRequest request) {
        return buildResponse(HttpStatus.CONFLICT, ex.getMessage(), request.getRequestURI(),
                Map.of("code", "PLACEMENT_POOL_LAST_PUBLISHED"));
    }

    @ExceptionHandler(com.ieltspath.content.domain.exception.PackageArchiveNotSupportedException.class)
    public ResponseEntity<ErrorResponse> handlePackageArchiveNotSupported(
            com.ieltspath.content.domain.exception.PackageArchiveNotSupportedException ex, HttpServletRequest request) {
        return buildResponse(HttpStatus.CONFLICT, ex.getMessage(), request.getRequestURI(),
                Map.of("code", "PACKAGE_ARCHIVE_NOT_SUPPORTED"));
    }

    @ExceptionHandler(DraftVersionExistsException.class)
    public ResponseEntity<ErrorResponse> handleDraftVersionExists(DraftVersionExistsException ex,
                                                                  HttpServletRequest request) {
        return buildResponse(HttpStatus.CONFLICT, ex.getMessage(), request.getRequestURI(),
                Map.of("code", "DRAFT_EXISTS"));
    }

    @ExceptionHandler(VersionNotDraftException.class)
    public ResponseEntity<ErrorResponse> handleVersionNotDraft(VersionNotDraftException ex,
                                                               HttpServletRequest request) {
        log.warn("Version change refused: version is not a draft");
        return buildResponse(HttpStatus.BAD_REQUEST, ex.getMessage(), request.getRequestURI(),
                Map.of("code", "VERSION_NOT_DRAFT"));
    }

    @ExceptionHandler(InvalidPackageTopicException.class)
    public ResponseEntity<ErrorResponse> handleInvalidPackageTopic(InvalidPackageTopicException ex,
                                                                   HttpServletRequest request) {
        return buildResponse(HttpStatus.BAD_REQUEST, ex.getMessage(), request.getRequestURI(),
                Map.of("code", "INVALID_PACKAGE_TOPIC"));
    }

    @ExceptionHandler(InvalidPackageCourseException.class)
    public ResponseEntity<ErrorResponse> handleInvalidPackageCourse(InvalidPackageCourseException ex,
                                                                    HttpServletRequest request) {
        return buildResponse(HttpStatus.BAD_REQUEST, ex.getMessage(), request.getRequestURI(),
                Map.of("code", "INVALID_PACKAGE_COURSE"));
    }

    @ExceptionHandler(InvalidCourseDraftException.class)
    public ResponseEntity<ErrorResponse> handleInvalidCourseDraft(InvalidCourseDraftException ex,
                                                                  HttpServletRequest request) {
        return buildResponse(HttpStatus.BAD_REQUEST, ex.getMessage(), request.getRequestURI(),
                Map.of("code", "INVALID_COURSE_DRAFT", "issues", ex.getIssues()));
    }

    @ExceptionHandler(CourseDraftErrorsException.class)
    public ResponseEntity<ErrorResponse> handleCourseDraftErrors(CourseDraftErrorsException ex,
                                                                 HttpServletRequest request) {
        return ex.isConflict()
                ? buildResponse(HttpStatus.CONFLICT, ex.getMessage(), request.getRequestURI(),
                        Map.of("code", "CODE_CONFLICT", "conflicts", ex.getIssues()))
                : buildResponse(HttpStatus.UNPROCESSABLE_ENTITY, ex.getMessage(), request.getRequestURI(),
                        Map.of("code", "COURSE_DRAFT_INVALID", "errors", ex.getIssues()));
    }

    @ExceptionHandler(ImportFileRejectedException.class)
    public ResponseEntity<ErrorResponse> handleImportFileRejected(ImportFileRejectedException ex,
                                                                  HttpServletRequest request) {
        HttpStatus status = ImportFileRejectedException.FILE_TOO_LARGE.equals(ex.getCode())
                ? HttpStatus.PAYLOAD_TOO_LARGE : HttpStatus.BAD_REQUEST;
        return buildResponse(status, ex.getMessage(), request.getRequestURI(), Map.of("code", ex.getCode()));
    }

    @ExceptionHandler(CourseImportInvalidException.class)
    public ResponseEntity<ErrorResponse> handleCourseImportInvalid(CourseImportInvalidException ex,
                                                                   HttpServletRequest request) {
        return buildResponse(HttpStatus.UNPROCESSABLE_ENTITY, ex.getMessage(), request.getRequestURI(),
                Map.of("code", "COURSE_IMPORT_INVALID", "valid", false,
                        "errors", ex.getErrors().stream()
                                .map(com.ieltspath.content.api.dto.response.CourseImportResponses.IssueResponse::from).toList(),
                        "warnings", ex.getWarnings().stream()
                                .map(com.ieltspath.content.api.dto.response.CourseImportResponses.IssueResponse::from).toList()));
    }

    @ExceptionHandler(ImportQuotaExceededException.class)
    public ResponseEntity<ErrorResponse> handleImportQuota(ImportQuotaExceededException ex, HttpServletRequest request) {
        return buildResponse(HttpStatus.TOO_MANY_REQUESTS, ex.getMessage(), request.getRequestURI(),
                Map.of("code", "IMPORT_QUOTA_EXCEEDED"));
    }

    @ExceptionHandler(InvalidDraftItemException.class)
    public ResponseEntity<ErrorResponse> handleInvalidDraftItem(InvalidDraftItemException ex,
                                                                HttpServletRequest request) {
        return buildResponse(HttpStatus.UNPROCESSABLE_ENTITY, ex.getMessage(), request.getRequestURI(),
                Map.of("code", "INVALID_DRAFT_ITEM", "reason", ex.getReason()));
    }

    @ExceptionHandler(UnknownErrorCodeException.class)
    public ResponseEntity<ErrorResponse> handleUnknownErrorCode(UnknownErrorCodeException ex,
                                                                HttpServletRequest request) {
        log.warn("Unknown error code refused: {}", ex.getMessage());
        return buildResponse(HttpStatus.UNPROCESSABLE_ENTITY, ex.getMessage(), request.getRequestURI(),
                Map.of("code", "UNKNOWN_ERROR_CODE"));
    }

    @ExceptionHandler(InvalidPackageLessonException.class)
    public ResponseEntity<ErrorResponse> handleInvalidPackageLesson(InvalidPackageLessonException ex,
                                                                    HttpServletRequest request) {
        log.warn("Package lesson refused: {}", ex.getMessage());
        return buildResponse(HttpStatus.UNPROCESSABLE_ENTITY, ex.getMessage(), request.getRequestURI(),
                Map.of("code", "INVALID_PACKAGE_LESSON"));
    }

    @ExceptionHandler(QuestionAlreadyUsedException.class)
    public ResponseEntity<ErrorResponse> handleQuestionAlreadyUsed(QuestionAlreadyUsedException ex,
                                                                  HttpServletRequest request) {
        log.warn("Package question usage refused: {}", ex.getMessage());
        return buildResponse(HttpStatus.UNPROCESSABLE_ENTITY, ex.getMessage(), request.getRequestURI(),
                Map.of("code", "QUESTION_ALREADY_USED", "conflicts", ex.getConflicts()));
    }

    @ExceptionHandler(QuestionPurposeMismatchException.class)
    public ResponseEntity<ErrorResponse> handleQuestionPurposeMismatch(QuestionPurposeMismatchException ex,
                                                                      HttpServletRequest request) {
        log.warn("Package question purpose refused: {}", ex.getMessage());
        return buildResponse(HttpStatus.UNPROCESSABLE_ENTITY, ex.getMessage(), request.getRequestURI(),
                Map.of("code", "QUESTION_PURPOSE_MISMATCH"));
    }

    @ExceptionHandler(QuestionNotPublishedException.class)
    public ResponseEntity<ErrorResponse> handleQuestionNotPublished(QuestionNotPublishedException ex,
                                                                    HttpServletRequest request) {
        return buildResponse(HttpStatus.UNPROCESSABLE_ENTITY, ex.getMessage(), request.getRequestURI(),
                Map.of("code", "QUESTION_NOT_PUBLISHED", "questions", ex.questions().stream()
                        .map(question -> Map.of("id", question.id(), "code", question.code(),
                                "section", question.section())).toList()));
    }

    @ExceptionHandler(TopicSkillLockedException.class)
    public ResponseEntity<ErrorResponse> handleTopicSkillLocked(TopicSkillLockedException ex, HttpServletRequest request) {
        log.warn("Topic skill change refused: {}", ex.getMessage());
        return buildResponse(HttpStatus.CONFLICT, ex.getMessage(), request.getRequestURI(),
                Map.of("code", "TOPIC_SKILL_LOCKED"));
    }

    @ExceptionHandler(RubricNotEditableException.class)
    public ResponseEntity<ErrorResponse> handleRubricNotEditable(RubricNotEditableException ex,
                                                                  HttpServletRequest request) {
        return buildResponse(HttpStatus.CONFLICT, ex.getMessage(), request.getRequestURI(),
                Map.of("code", "RUBRIC_NOT_EDITABLE"));
    }

    @ExceptionHandler(DuplicateCourseException.class)
    public ResponseEntity<ErrorResponse> handleDuplicateCourse(DuplicateCourseException ex, HttpServletRequest request) {
        log.warn("Course conflict: {}", ex.getMessage());
        return buildResponse(HttpStatus.CONFLICT, ex.getMessage(), request.getRequestURI(), null);
    }

    @ExceptionHandler(CourseNotEmptyException.class)
    public ResponseEntity<ErrorResponse> handleCourseNotEmpty(CourseNotEmptyException ex, HttpServletRequest request) {
        log.warn("Course delete refused: {}", ex.getMessage());
        return buildResponse(HttpStatus.CONFLICT, ex.getMessage(), request.getRequestURI(),
                Map.of("code", "COURSE_NOT_EMPTY"));
    }

    @ExceptionHandler(DuplicateLessonResourceOrderException.class)
    public ResponseEntity<ErrorResponse> handleDuplicateLessonResourceOrder(DuplicateLessonResourceOrderException ex,
                                                                           HttpServletRequest request) {
        log.warn("Lesson resource conflict: {}", ex.getMessage());
        return buildResponse(HttpStatus.CONFLICT, ex.getMessage(), request.getRequestURI(),
                Map.of("code", "DUPLICATE_RESOURCE_ORDER"));
    }

    @ExceptionHandler(DifficultyRequiredException.class)
    public ResponseEntity<ErrorResponse> handleDifficultyRequired(DifficultyRequiredException ex,
                                                                    HttpServletRequest request) {
        log.warn("Question version refused: {}", ex.getMessage());
        return buildResponse(HttpStatus.BAD_REQUEST, ex.getMessage(), request.getRequestURI(),
                Map.of("code", "DIFFICULTY_REQUIRED"));
    }

    @ExceptionHandler(QuestionDifficultyRequiredForPublicationException.class)
    public ResponseEntity<ErrorResponse> handleQuestionDifficultyRequiredForPublication(
            QuestionDifficultyRequiredForPublicationException ex, HttpServletRequest request) {
        return buildResponse(HttpStatus.UNPROCESSABLE_ENTITY, ex.getMessage(), request.getRequestURI(),
                Map.of("code", "DIFFICULTY_REQUIRED"));
    }

    @ExceptionHandler(QuestionVersionNotPublishableException.class)
    public ResponseEntity<ErrorResponse> handleQuestionVersionNotPublishable(QuestionVersionNotPublishableException ex,
                                                                              HttpServletRequest request) {
        return buildResponse(HttpStatus.UNPROCESSABLE_ENTITY, ex.getMessage(), request.getRequestURI(),
                Map.of("code", "QUESTION_VERSION_NOT_PUBLISHABLE"));
    }

    @ExceptionHandler(ShortWritingInvalidException.class)
    public ResponseEntity<ErrorResponse> handleShortWritingInvalid(ShortWritingInvalidException ex,
                                                                   HttpServletRequest request) {
        return buildResponse(HttpStatus.UNPROCESSABLE_ENTITY, ex.getMessage(), request.getRequestURI(),
                Map.of("code", ex.getCode()));
    }

    @ExceptionHandler(QuestionVersionStateException.class)
    public ResponseEntity<ErrorResponse> handleQuestionVersionState(QuestionVersionStateException ex,
                                                                     HttpServletRequest request) {
        return buildResponse(HttpStatus.CONFLICT, ex.getMessage(), request.getRequestURI(),
                Map.of("code", "QUESTION_VERSION_STATE_INVALID"));
    }

    @ExceptionHandler(QuestionVersionInUseException.class)
    public ResponseEntity<ErrorResponse> handleQuestionVersionInUse(QuestionVersionInUseException ex,
                                                                     HttpServletRequest request) {
        return buildResponse(HttpStatus.CONFLICT, ex.getMessage(), request.getRequestURI(),
                Map.of("code", "QUESTION_VERSION_IN_USE"));
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ErrorResponse> handleValidationException(MethodArgumentNotValidException ex, HttpServletRequest request) {
        Map<String, Object> details = new HashMap<>();
        for (FieldError error : ex.getBindingResult().getFieldErrors()) {
            details.put(error.getField(), error.getDefaultMessage());
        }
        return buildResponse(HttpStatus.BAD_REQUEST, "Dữ liệu gửi lên không hợp lệ", request.getRequestURI(), details);
    }

    @ExceptionHandler(PrerequisiteCycleException.class)
    public ResponseEntity<ErrorResponse> handlePrerequisiteCycle(PrerequisiteCycleException ex,
                                                                 HttpServletRequest request) {
        return buildResponse(HttpStatus.UNPROCESSABLE_ENTITY, ex.getMessage(), request.getRequestURI(),
                Map.of("code", "PREREQUISITE_CYCLE", "cycle", ex.getCycle()));
    }

    @ExceptionHandler(InvalidPrerequisiteException.class)
    public ResponseEntity<ErrorResponse> handleInvalidPrerequisites(InvalidPrerequisiteException ex,
                                                                     HttpServletRequest request) {
        return buildResponse(HttpStatus.UNPROCESSABLE_ENTITY, ex.getMessage(), request.getRequestURI(),
                Map.of("code", "PREREQUISITE_INVALID", "invalidIds", ex.getInvalidIds()));
    }

    @ExceptionHandler(PrerequisiteLevelException.class)
    public ResponseEntity<ErrorResponse> handlePrerequisiteLevel(PrerequisiteLevelException ex,
                                                                 HttpServletRequest request) {
        return buildResponse(HttpStatus.UNPROCESSABLE_ENTITY, ex.getMessage(), request.getRequestURI(),
                Map.of("code", "PREREQUISITE_LEVEL_INVALID", "invalidIds", ex.getInvalidIds()));
    }

    @ExceptionHandler(KnowledgePointInUseException.class)
    public ResponseEntity<ErrorResponse> handleKnowledgePointInUse(KnowledgePointInUseException ex,
                                                                    HttpServletRequest request) {
        return buildResponse(HttpStatus.CONFLICT, ex.getMessage(), request.getRequestURI(),
                Map.of("code", "KNOWLEDGE_POINT_IN_USE"));
    }

    @ExceptionHandler(InvalidKnowledgePointCodeException.class)
    public ResponseEntity<ErrorResponse> handleInvalidKnowledgePointCode(InvalidKnowledgePointCodeException ex,
                                                                          HttpServletRequest request) {
        return buildResponse(HttpStatus.BAD_REQUEST, ex.getMessage(), request.getRequestURI(),
                Map.of("code", "INVALID_KNOWLEDGE_POINT_CODE"));
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<ErrorResponse> handleUnreadableRequest(HttpMessageNotReadableException ex,
                                                                   HttpServletRequest request) {
        log.warn("Malformed request body: {}", ex.getMessage());
        return buildResponse(HttpStatus.BAD_REQUEST, "Nội dung yêu cầu không đúng định dạng", request.getRequestURI(), null);
    }

    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    public ResponseEntity<ErrorResponse> handleInvalidParameter(MethodArgumentTypeMismatchException ex,
                                                               HttpServletRequest request) {
        return buildResponse(HttpStatus.BAD_REQUEST, "Giá trị của tham số " + ex.getName() + " không hợp lệ",
                request.getRequestURI(), null);
    }

    @ExceptionHandler(MissingServletRequestParameterException.class)
    public ResponseEntity<ErrorResponse> handleMissingParameter(MissingServletRequestParameterException ex,
                                                               HttpServletRequest request) {
        return buildResponse(HttpStatus.BAD_REQUEST, "Thiếu tham số " + ex.getParameterName(),
                request.getRequestURI(), null);
    }

    @ExceptionHandler(AccessDeniedException.class)
    public ResponseEntity<ErrorResponse> handleAccessDeniedException(AccessDeniedException ex, HttpServletRequest request) {
        log.warn("Access denied: {}", ex.getMessage());
        return buildResponse(HttpStatus.FORBIDDEN, "Bạn không có quyền thực hiện thao tác này", request.getRequestURI(), null);
    }

    @ExceptionHandler(InvalidLessonBlockException.class)
    public ResponseEntity<ErrorResponse> handleInvalidLessonBlock(InvalidLessonBlockException ex, HttpServletRequest request) {
        log.error("Lesson data breaks a block rule at {}: {}", request.getRequestURI(), ex.getMessage());
        return buildResponse(HttpStatus.INTERNAL_SERVER_ERROR, ex.getMessage(), request.getRequestURI(),
                Map.of("code", "INVALID_LESSON_BLOCK"));
    }

    @ExceptionHandler(LessonBlockInvalidException.class)
    public ResponseEntity<ErrorResponse> handleLessonBlockInvalid(LessonBlockInvalidException ex, HttpServletRequest request) {
        return buildResponse(HttpStatus.UNPROCESSABLE_ENTITY, ex.getMessage(), request.getRequestURI(),
                Map.of("code", "LESSON_BLOCK_INVALID"));
    }

    @ExceptionHandler(LessonExerciseLockedException.class)
    public ResponseEntity<ErrorResponse> handleLessonExerciseLocked(LessonExerciseLockedException ex, HttpServletRequest request) {
        return buildResponse(HttpStatus.CONFLICT, ex.getMessage(), request.getRequestURI(),
                Map.of("code", "LESSON_EXERCISE_LOCKED"));
    }

    @ExceptionHandler(QuestionAlreadyOwnedException.class)
    public ResponseEntity<ErrorResponse> handleQuestionAlreadyOwned(QuestionAlreadyOwnedException ex, HttpServletRequest request) {
        return buildResponse(HttpStatus.CONFLICT, ex.getMessage(), request.getRequestURI(),
                Map.of("code", "QUESTION_ALREADY_OWNED",
                        "questionVersionIds", ex.getQuestionVersionIds().stream().map(java.util.UUID::toString).toList()));
    }

    @ExceptionHandler(LessonSortConflictException.class)
    public ResponseEntity<ErrorResponse> handleLessonSortConflict(LessonSortConflictException ex, HttpServletRequest request) {
        return buildResponse(HttpStatus.CONFLICT, ex.getMessage(), request.getRequestURI(),
                Map.of("code", "LESSON_SORT_CONFLICT"));
    }

    @ExceptionHandler(LessonNotPublishableException.class)
    public ResponseEntity<ErrorResponse> handleLessonNotPublishable(LessonNotPublishableException ex, HttpServletRequest request) {
        return buildResponse(HttpStatus.UNPROCESSABLE_ENTITY, ex.getMessage(), request.getRequestURI(),
                Map.of("code", "LESSON_NOT_PUBLISHABLE", "issues", ex.getIssues()));
    }

    @ExceptionHandler(VocabularyServiceUnavailableException.class)
    public ResponseEntity<ErrorResponse> handleVocabularyUnavailable(VocabularyServiceUnavailableException ex, HttpServletRequest request) {
        return buildResponse(HttpStatus.SERVICE_UNAVAILABLE, ex.getMessage(), request.getRequestURI(),
                Map.of("code", "VOCABULARY_SERVICE_UNAVAILABLE"));
    }

    @ExceptionHandler(UploadRejectedException.class)
    public ResponseEntity<ErrorResponse> handleUploadRejected(UploadRejectedException ex, HttpServletRequest request) {
        boolean document = request.getRequestURI().endsWith("/media/document");
        return switch (ex.reason()) {
            case TOO_LARGE -> buildResponse(HttpStatus.PAYLOAD_TOO_LARGE, "Tệp lớn hơn giới hạn cho phép",
                    request.getRequestURI(), Map.of("code", document ? "DOCUMENT_TOO_LARGE" : "AUDIO_TOO_LARGE"));
            case EMPTY -> buildResponse(HttpStatus.BAD_REQUEST, "Tệp không có nội dung", request.getRequestURI(),
                    Map.of("code", "EMPTY_FILE"));
            case TYPE_NOT_ALLOWED, CONTENT_MISMATCH -> document
                    ? buildResponse(HttpStatus.BAD_REQUEST, "Tệp không phải là PDF", request.getRequestURI(),
                            Map.of("code", "UNSUPPORTED_DOCUMENT"))
                    : buildResponse(HttpStatus.BAD_REQUEST, "Tệp không phải định dạng âm thanh được hỗ trợ",
                            request.getRequestURI(), Map.of("code", "UNSUPPORTED_AUDIO"));
        };
    }

    @ExceptionHandler(MaxUploadSizeExceededException.class)
    public ResponseEntity<ErrorResponse> handleMaxUploadSize(MaxUploadSizeExceededException ex,
                                                             HttpServletRequest request) {
        String uri = request.getRequestURI();
        String code = uri.contains("/course-import") ? ImportFileRejectedException.FILE_TOO_LARGE
                : uri.endsWith("/media/document") ? "DOCUMENT_TOO_LARGE" : "AUDIO_TOO_LARGE";
        return buildResponse(HttpStatus.PAYLOAD_TOO_LARGE, "Tệp lớn hơn giới hạn cho phép",
                request.getRequestURI(), Map.of("code", code));
    }

    @ExceptionHandler(MissingServletRequestPartException.class)
    public ResponseEntity<ErrorResponse> handleMissingPart(MissingServletRequestPartException ex,
                                                           HttpServletRequest request) {
        return buildResponse(HttpStatus.BAD_REQUEST, "Thiếu phần \"" + ex.getRequestPartName() + "\" trong yêu cầu",
                request.getRequestURI(), Map.of("code", "MISSING_PART"));
    }

    @ExceptionHandler(StorageException.class)
    public ResponseEntity<ErrorResponse> handleStorage(StorageException ex, HttpServletRequest request) {
        log.error("Storage operation failed: operation={} reason={}", ex.operation(), ex.reason());
        return buildResponse(HttpStatus.SERVICE_UNAVAILABLE, "Kho lưu trữ tệp tạm thời chưa khả dụng, vui lòng thử lại sau", request.getRequestURI(),
                Map.of("code", "STORAGE_UNAVAILABLE"));
    }

    @ExceptionHandler(InvalidMediaReferenceException.class)
    public ResponseEntity<ErrorResponse> handleInvalidMediaReference(InvalidMediaReferenceException ex, HttpServletRequest request) {
        log.error("Stored media reference rejected at {}: {}", request.getRequestURI(), ex.getMessage());
        return buildResponse(HttpStatus.INTERNAL_SERVER_ERROR, ex.getMessage(), request.getRequestURI(),
                Map.of("code", "INVALID_MEDIA_REFERENCE"));
    }

    @ExceptionHandler(HttpRequestMethodNotSupportedException.class)
    public ResponseEntity<ErrorResponse> methodNotAllowed(HttpRequestMethodNotSupportedException ex,
                                                          HttpServletRequest request) {
        return buildResponse(HttpStatus.METHOD_NOT_ALLOWED, "Phương thức này không được hỗ trợ.", request.getRequestURI(), null);
    }

    /** A path no controller serves is a missing resource, not a server fault. */
    @ExceptionHandler({NoResourceFoundException.class, NoHandlerFoundException.class})
    public ResponseEntity<ErrorResponse> noResource(Exception ex, HttpServletRequest request) {
        return buildResponse(HttpStatus.NOT_FOUND, "Không tìm thấy dữ liệu được yêu cầu.", request.getRequestURI(), null);
    }

    @ExceptionHandler(com.ieltspath.events.messaging.UnknownDeadLetterQueueException.class)
    public ResponseEntity<ErrorResponse> unknownDeadLetterQueue(Exception e, HttpServletRequest request) {
        return buildResponse(HttpStatus.NOT_FOUND, "Không tìm thấy hàng đợi lỗi này.", request.getRequestURI(), java.util.Map.of("code", "UNKNOWN_DEAD_LETTER_QUEUE"));
    }

    @ExceptionHandler(com.ieltspath.events.messaging.InvalidDeadLetterBatchException.class)
    public ResponseEntity<ErrorResponse> invalidDeadLetterBatch(Exception e, HttpServletRequest request) {
        return buildResponse(HttpStatus.BAD_REQUEST, "Số tin mỗi lượt phải từ 1 đến 500.", request.getRequestURI(), java.util.Map.of("code", "INVALID_DEAD_LETTER_BATCH"));
    }

    @ExceptionHandler(com.ieltspath.events.messaging.DeadLetterReplayStoppedException.class)
    public ResponseEntity<ErrorResponse> deadLetterReplayStopped(
            com.ieltspath.events.messaging.DeadLetterReplayStoppedException e, HttpServletRequest request) {
        org.slf4j.LoggerFactory.getLogger(GlobalExceptionHandler.class).error("Dead-letter replay stopped part way", e);
        java.util.Map<String, Object> details = new java.util.LinkedHashMap<>();
        details.put("code", "DEAD_LETTER_REPLAY_STOPPED");
        details.put("moved", String.valueOf(e.moved()));
        if (e.remaining() != null) {
            details.put("remaining", String.valueOf(e.remaining()));
        }
        return buildResponse(HttpStatus.SERVICE_UNAVAILABLE, "Chạy lại bị dừng giữa chừng: đã gửi lại " + e.moved() + " tin. Hãy kiểm tra RabbitMQ rồi chạy lại phần còn lại.", request.getRequestURI(), details);
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<ErrorResponse> handleGenericException(Exception ex, HttpServletRequest request) {
        log.error("Unhandled exception processing request: {}", request.getRequestURI(), ex);
        return buildResponse(HttpStatus.INTERNAL_SERVER_ERROR, "Hệ thống gặp lỗi, vui lòng thử lại sau", request.getRequestURI(), null);
    }

    private ResponseEntity<ErrorResponse> buildResponse(HttpStatus status, String message, String path,
                                                        Map<String, Object> details) {
        String userMessage = VietnameseErrorMessages.userFacing(status.value(), message);
        if (!userMessage.equals(message)) {
            log.warn("Error message without Vietnamese text replaced for the client: status={} path={} message={}",
                    status.value(), path, message);
        }
        ErrorResponse response = new ErrorResponse(
                LocalDateTime.now(),
                status.value(),
                status.getReasonPhrase(),
                userMessage,
                path,
                details
        );
        return ResponseEntity.status(status).body(response);
    }
}

