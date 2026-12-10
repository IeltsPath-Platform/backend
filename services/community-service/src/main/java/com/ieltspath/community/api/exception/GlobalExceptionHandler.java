package com.ieltspath.community.api.exception;

import com.ieltspath.community.domain.exception.*;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.ConstraintViolationException;
import org.springframework.http.*;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.*;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.servlet.NoHandlerFoundException;
import org.springframework.web.servlet.resource.NoResourceFoundException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.web.context.request.async.AsyncRequestNotUsableException;

import java.time.LocalDateTime;
import java.util.*;

@RestControllerAdvice
public class GlobalExceptionHandler {
    private static final Logger LOG = LoggerFactory.getLogger(GlobalExceptionHandler.class);
    /** The client left before the response was written (reload, navigation, abort): there is nobody to answer. */
    @ExceptionHandler(AsyncRequestNotUsableException.class)
    void handleClientAbort(HttpServletRequest request) {
        LOG.debug("Client disconnected before response completed path={}", request.getRequestURI());
    }

    @ExceptionHandler(FeatureRetiredException.class)
    ResponseEntity<ErrorResponse> retired(FeatureRetiredException e, HttpServletRequest r) {
        return error(HttpStatus.GONE, e.getMessage(), r, Map.of("code", FeatureRetiredException.CODE));
    }

    @ExceptionHandler(CommunityUnavailableException.class)
    ResponseEntity<ErrorResponse> unavailable(Exception e, HttpServletRequest r) {
        return error(HttpStatus.SERVICE_UNAVAILABLE, e.getMessage(), r, null);
    }
    @ExceptionHandler({CommunityNotFoundException.class, NoResourceFoundException.class, NoHandlerFoundException.class})
    ResponseEntity<ErrorResponse> notFound(Exception e, HttpServletRequest r) {
        String message = e.getMessage() != null && !e.getMessage().isBlank()
                ? e.getMessage() : "Không tìm thấy nội dung được yêu cầu.";
        return error(HttpStatus.NOT_FOUND, message, r, null);
    }

    @ExceptionHandler({CommunityForbiddenException.class, AccessDeniedException.class})
    ResponseEntity<ErrorResponse> forbidden(Exception e, HttpServletRequest r) {
        if (e instanceof CommunityForbiddenException cfe && cfe.getCode() != null) {
            String message = com.ieltspath.commonsecurity.error.VietnameseErrorMessages.userFacing(
                    HttpStatus.FORBIDDEN.value(), cfe.getMessage());
            return error(HttpStatus.FORBIDDEN, message, r, Map.of("code", cfe.getCode()));
        }
        return error(HttpStatus.FORBIDDEN, "Bạn không được phép thực hiện thao tác này.", r, null);
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    ResponseEntity<ErrorResponse> validation(MethodArgumentNotValidException e, HttpServletRequest r) {
        Map<String, String> d = new LinkedHashMap<>();
        e.getBindingResult().getFieldErrors().forEach(f -> d.put(f.getField(), f.getDefaultMessage()));
        return error(HttpStatus.BAD_REQUEST, "Dữ liệu gửi lên không hợp lệ", r, d);
    }

    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    ResponseEntity<ErrorResponse> typeMismatch(MethodArgumentTypeMismatchException e, HttpServletRequest r) {
        String name = e.getName() != null && !e.getName().isBlank() ? e.getName() : "parameter";
        return error(HttpStatus.BAD_REQUEST, "Giá trị gửi lên không hợp lệ. Vui lòng kiểm tra lại.",
                r, Map.of("parameter", name));
    }

    @ExceptionHandler(ConstraintViolationException.class)
    ResponseEntity<ErrorResponse> constraintViolation(ConstraintViolationException e, HttpServletRequest r) {
        return error(HttpStatus.BAD_REQUEST, "Dữ liệu gửi lên chưa đáp ứng điều kiện. Vui lòng kiểm tra lại.", r, null);
    }

    @ExceptionHandler(com.ieltspath.commonstorage.UploadRejectedException.class)
    ResponseEntity<ErrorResponse> uploadRejected(com.ieltspath.commonstorage.UploadRejectedException e, HttpServletRequest r) {
        HttpStatus status = switch (e.reason()) {
            case TOO_LARGE -> HttpStatus.PAYLOAD_TOO_LARGE;
            case TYPE_NOT_ALLOWED -> HttpStatus.UNSUPPORTED_MEDIA_TYPE;
            default -> HttpStatus.BAD_REQUEST;
        };
        return error(status, e.getMessage(), r, null);
    }

    @ExceptionHandler(org.springframework.web.multipart.MaxUploadSizeExceededException.class)
    ResponseEntity<ErrorResponse> maxUploadSize(org.springframework.web.multipart.MaxUploadSizeExceededException e, HttpServletRequest r) {
        return error(HttpStatus.PAYLOAD_TOO_LARGE, "Kích thước tệp vượt quá giới hạn cho phép.", r, null);
    }

    @ExceptionHandler(CommunityRateLimitExceededException.class)
    ResponseEntity<ErrorResponse> rateLimited(CommunityRateLimitExceededException e, HttpServletRequest r) {
        return error(HttpStatus.TOO_MANY_REQUESTS, e.getMessage(), r, null);
    }

    @ExceptionHandler(com.ieltspath.commonstorage.StorageException.class)
    ResponseEntity<ErrorResponse> storage(com.ieltspath.commonstorage.StorageException e, HttpServletRequest r) {
        if (e.reason() == com.ieltspath.commonstorage.StorageException.Reason.UNAVAILABLE) {
            return error(HttpStatus.SERVICE_UNAVAILABLE,
                    "Dịch vụ lưu trữ tạm thời không khả dụng. Vui lòng thử lại sau.", r, null);
        }
        LOG.error("Storage operation failed operation={} reason={} ref={}", e.operation(), e.reason(), e.ref());
        return error(HttpStatus.INTERNAL_SERVER_ERROR, "Thao tác lưu trữ thất bại. Vui lòng thử lại sau.", r, null);
    }

    @ExceptionHandler({CommunityException.class, IllegalArgumentException.class})
    ResponseEntity<ErrorResponse> badRequest(Exception e, HttpServletRequest r) {
        return error(HttpStatus.BAD_REQUEST, e.getMessage(), r, null);
    }

    @ExceptionHandler(CommunityConflictException.class)
    ResponseEntity<ErrorResponse> communityConflict(CommunityConflictException e, HttpServletRequest r) {
        return error(HttpStatus.CONFLICT, e.getMessage(), r, null);
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    ResponseEntity<ErrorResponse> unreadableRequest(HttpMessageNotReadableException e, HttpServletRequest r) {
        return error(HttpStatus.BAD_REQUEST,
                "Nội dung gửi lên có giá trị không hợp lệ hoặc không đọc được. Vui lòng kiểm tra lại.", r, null);
    }

    @ExceptionHandler({ObjectOptimisticLockingFailureException.class, DataIntegrityViolationException.class})
    ResponseEntity<ErrorResponse> conflict(Exception e, HttpServletRequest r) {
        return error(HttpStatus.CONFLICT, "Nội dung đã được cập nhật. Vui lòng tải lại và thử lại.", r, null);
    }

    @ExceptionHandler(org.springframework.web.bind.MissingServletRequestParameterException.class)
    ResponseEntity<ErrorResponse> missingParam(org.springframework.web.bind.MissingServletRequestParameterException e, HttpServletRequest r) {
        return error(HttpStatus.BAD_REQUEST, "Thiếu thông tin bắt buộc trong yêu cầu. Vui lòng kiểm tra lại.",
                r, Map.of("parameter", e.getParameterName()));
    }

    @ExceptionHandler(org.springframework.web.HttpMediaTypeNotSupportedException.class)
    ResponseEntity<ErrorResponse> unsupportedMediaType(org.springframework.web.HttpMediaTypeNotSupportedException e, HttpServletRequest r) {
        return error(HttpStatus.UNSUPPORTED_MEDIA_TYPE, e.getMessage(), r, null);
    }

    @ExceptionHandler(org.springframework.web.HttpMediaTypeNotAcceptableException.class)
    ResponseEntity<ErrorResponse> notAcceptable(org.springframework.web.HttpMediaTypeNotAcceptableException e, HttpServletRequest r) {
        return error(HttpStatus.NOT_ACCEPTABLE, e.getMessage(), r, null);
    }

    @ExceptionHandler(org.springframework.web.HttpRequestMethodNotSupportedException.class)
    ResponseEntity<ErrorResponse> methodNotAllowed(org.springframework.web.HttpRequestMethodNotSupportedException e, HttpServletRequest r) {
        return error(HttpStatus.METHOD_NOT_ALLOWED, e.getMessage(), r, null);
    }

    @ExceptionHandler(com.ieltspath.events.messaging.UnknownDeadLetterQueueException.class)
    public ResponseEntity<ErrorResponse> unknownDeadLetterQueue(Exception e, HttpServletRequest request) {
        return error(HttpStatus.NOT_FOUND, "Không tìm thấy hàng đợi lỗi này.", request, java.util.Map.of("code", "UNKNOWN_DEAD_LETTER_QUEUE"));
    }

    @ExceptionHandler(com.ieltspath.events.messaging.InvalidDeadLetterBatchException.class)
    public ResponseEntity<ErrorResponse> invalidDeadLetterBatch(Exception e, HttpServletRequest request) {
        return error(HttpStatus.BAD_REQUEST, "Số tin mỗi lượt phải từ 1 đến 500.", request, java.util.Map.of("code", "INVALID_DEAD_LETTER_BATCH"));
    }

    @ExceptionHandler(com.ieltspath.events.messaging.DeadLetterReplayStoppedException.class)
    public ResponseEntity<ErrorResponse> deadLetterReplayStopped(
            com.ieltspath.events.messaging.DeadLetterReplayStoppedException e, HttpServletRequest request) {
        org.slf4j.LoggerFactory.getLogger(GlobalExceptionHandler.class).error("Dead-letter replay stopped part way", e);
        java.util.Map<String, String> details = new java.util.LinkedHashMap<>();
        details.put("code", "DEAD_LETTER_REPLAY_STOPPED");
        details.put("moved", String.valueOf(e.moved()));
        if (e.remaining() != null) {
            details.put("remaining", String.valueOf(e.remaining()));
        }
        return error(HttpStatus.SERVICE_UNAVAILABLE, "Chạy lại bị dừng giữa chừng: đã gửi lại " + e.moved() + " tin. Hãy kiểm tra RabbitMQ rồi chạy lại phần còn lại.", request, details);
    }

    @ExceptionHandler(Exception.class)
    ResponseEntity<ErrorResponse> unexpected(Exception e, HttpServletRequest r) {
        LOG.error(
                "Unexpected community error correlationId={} path={}",
                r.getHeader("X-Correlation-Id"),
                r.getRequestURI(),
                e
        );
        return error(HttpStatus.INTERNAL_SERVER_ERROR, "Hệ thống gặp lỗi không xác định. Vui lòng thử lại sau.", r, null);
    }

    private ResponseEntity<ErrorResponse> error(
            HttpStatus status,
            String message,
            HttpServletRequest request,
            Map<String, String> details
    ) {
        // Safety net required for every service: a message without Vietnamese letters is replaced by the generic
        // Vietnamese sentence for its status, and the original is logged for developers.
        String userFacing = com.ieltspath.commonsecurity.error.VietnameseErrorMessages.userFacing(status.value(), message);
        if (!userFacing.equals(message)) {
            LOG.info("Replaced a non-Vietnamese error message status={} path={} original={}",
                    status.value(), request.getRequestURI(), message);
        }
        ErrorResponse response = new ErrorResponse(
                LocalDateTime.now(),
                status.value(),
                status.getReasonPhrase(),
                userFacing,
                request.getRequestURI(),
                details
        );
        return ResponseEntity.status(status).body(response);
    }
}
