package com.ieltspath.library.api.exception;

import com.ieltspath.commonstorage.StorageException;
import com.ieltspath.commonstorage.UploadRejectedException;
import com.ieltspath.commonsecurity.error.VietnameseErrorMessages;
import com.ieltspath.library.domain.exception.ConflictException;
import com.ieltspath.library.domain.exception.ContentDomainException;
import com.ieltspath.library.domain.exception.DuplicateCodeException;
import com.ieltspath.library.domain.exception.InvalidContentStateException;
import com.ieltspath.library.domain.exception.InvalidDataException;
import com.ieltspath.library.domain.exception.ResourceNotFoundException;
import com.ieltspath.library.domain.exception.VideoNotFoundException;
import com.ieltspath.library.domain.exception.VocabularyNotFoundException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.ConstraintViolationException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.validation.FieldError;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.method.annotation.HandlerMethodValidationException;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.context.request.async.AsyncRequestNotUsableException;

import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.Map;

@RestControllerAdvice
public class GlobalExceptionHandler {
    @ExceptionHandler(com.ieltspath.search.InvalidSearchException.class)
    public ResponseEntity<ErrorResponse> invalidSearch(com.ieltspath.search.InvalidSearchException ex,HttpServletRequest request){
        return buildResponse(HttpStatus.BAD_REQUEST,ex.getMessage(),request.getRequestURI(),Map.of("code",ex.code()));
    }

    /** The client left before the response was written (reload, navigation, abort): there is nobody to answer. */
    @ExceptionHandler(AsyncRequestNotUsableException.class)
    void handleClientAbort(HttpServletRequest request) {
        log.debug("Client disconnected before response completed path={}", request.getRequestURI());
    }

    @ExceptionHandler(com.ieltspath.library.application.exception.StudyRequestException.class)
    public ResponseEntity<ErrorResponse> handleStudyRequest(com.ieltspath.library.application.exception.StudyRequestException ex,
                                                           HttpServletRequest request) {
        HttpStatus status = statusOf(ex.kind());
        return ResponseEntity.status(status).body(new ErrorResponse(LocalDateTime.now(), status.value(),
                status.getReasonPhrase(), userFacing(status, ex.getMessage()), request.getRequestURI(),
                ex.details(), ex.code()));
    }

    private static HttpStatus statusOf(com.ieltspath.library.application.exception.StudyRequestException.Kind kind) {
        return switch (kind) {
            case INVALID -> HttpStatus.BAD_REQUEST;
            case NOT_FOUND -> HttpStatus.NOT_FOUND;
            case CONFLICT -> HttpStatus.CONFLICT;
            case REJECTED -> HttpStatus.UNPROCESSABLE_ENTITY;
            case PAYMENT_REQUIRED -> HttpStatus.PAYMENT_REQUIRED;
            case UNAVAILABLE -> HttpStatus.SERVICE_UNAVAILABLE;
        };
    }

    private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    @ExceptionHandler({org.springframework.dao.QueryTimeoutException.class,
            org.springframework.transaction.TransactionTimedOutException.class})
    public ResponseEntity<ErrorResponse> handleQueryTimeout(Exception ex, HttpServletRequest request) {
        log.warn("Database query timed out: {}", request.getRequestURI());
        return buildResponse(HttpStatus.SERVICE_UNAVAILABLE, "Dịch vụ đang bận. Vui lòng thử lại.",
                request.getRequestURI(), null);
    }

    @ExceptionHandler({
            VocabularyNotFoundException.class,
            VideoNotFoundException.class
    })
    public ResponseEntity<ErrorResponse> handleNotFoundException(ContentDomainException ex, HttpServletRequest request) {
        log.warn("Resource not found: {}", ex.getMessage());
        return buildResponse(HttpStatus.NOT_FOUND, ex.getMessage(), request.getRequestURI(), null);
    }

    @ExceptionHandler(ResourceNotFoundException.class)
    public ResponseEntity<ErrorResponse> handlePersonalLibraryNotFound(ResourceNotFoundException ex,
                                                                         HttpServletRequest request) {
        return buildResponse(HttpStatus.NOT_FOUND, "Không tìm thấy", request.getRequestURI(), null);
    }

    @ExceptionHandler(ConflictException.class)
    public ResponseEntity<ErrorResponse> handlePersonalLibraryConflict(ConflictException ex,
                                                                         HttpServletRequest request) {
        return buildResponse(HttpStatus.CONFLICT, "Dữ liệu đã tồn tại", request.getRequestURI(), null);
    }

    @ExceptionHandler(InvalidDataException.class)
    public ResponseEntity<ErrorResponse> handleInvalidDataException(InvalidDataException ex,
                                                                   HttpServletRequest request) {
        String message = ex.getMessage() != null && !ex.getMessage().isBlank() ? ex.getMessage() : "Dữ liệu không hợp lệ";
        return buildResponse(HttpStatus.BAD_REQUEST, message, request.getRequestURI(), null);
    }

    @ExceptionHandler({IllegalStateException.class,
            MissingServletRequestParameterException.class, MethodArgumentTypeMismatchException.class})
    public ResponseEntity<ErrorResponse> handlePersonalLibraryBadRequest(Exception ex,
                                                                           HttpServletRequest request) {
        return buildResponse(HttpStatus.BAD_REQUEST, "Dữ liệu không hợp lệ", request.getRequestURI(), null);
    }

    @ExceptionHandler({
            DuplicateCodeException.class,
            InvalidContentStateException.class
    })
    public ResponseEntity<ErrorResponse> handleBadRequestException(Exception ex, HttpServletRequest request) {
        log.warn("Bad request: {}", ex.getMessage());
        return buildResponse(HttpStatus.BAD_REQUEST, ex.getMessage(), request.getRequestURI(), null);
    }

    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<ErrorResponse> handleIllegalArgumentException(IllegalArgumentException ex,
                                                                          HttpServletRequest request) {
        return buildResponse(HttpStatus.BAD_REQUEST,
                messageForPath(request, "Dữ liệu không hợp lệ", ex.getMessage()), request.getRequestURI(), null);
    }

    @ExceptionHandler(UploadRejectedException.class)
    public ResponseEntity<ErrorResponse> handleUploadRejected(UploadRejectedException ex,
                                                               HttpServletRequest request) {
        HttpStatus status = ex.reason() == UploadRejectedException.Reason.TOO_LARGE
                ? HttpStatus.PAYLOAD_TOO_LARGE
                : HttpStatus.BAD_REQUEST;
        String message = switch (ex.reason()) {
            case EMPTY -> "Tệp tải lên không được để trống";
            case TOO_LARGE -> "Kích thước tệp vượt quá giới hạn cho phép";
            case TYPE_NOT_ALLOWED, CONTENT_MISMATCH -> "Định dạng tệp không được hỗ trợ";
        };
        return buildResponse(status, message, request.getRequestURI(), null);
    }

    @ExceptionHandler(MaxUploadSizeExceededException.class)
    public ResponseEntity<ErrorResponse> handleMaxUploadSizeExceeded(MaxUploadSizeExceededException ex,
                                                                     HttpServletRequest request) {
        return buildResponse(HttpStatus.PAYLOAD_TOO_LARGE, "Kích thước tệp vượt quá giới hạn cho phép", request.getRequestURI(), null);
    }

    @ExceptionHandler(StorageException.class)
    public ResponseEntity<ErrorResponse> handleStorageException(StorageException ex,
                                                                HttpServletRequest request) {
        log.error("Lỗi thao tác lưu trữ: operation={} reason={}", ex.operation(), ex.reason());
        return buildResponse(HttpStatus.SERVICE_UNAVAILABLE, "Dịch vụ lưu trữ hiện không khả dụng", request.getRequestURI(), null);
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ErrorResponse> handleValidationException(MethodArgumentNotValidException ex, HttpServletRequest request) {
        Map<String, String> details = new HashMap<>();
        for (FieldError error : ex.getBindingResult().getFieldErrors()) {
            details.put(error.getField(), error.getDefaultMessage());
        }
        return buildResponse(HttpStatus.BAD_REQUEST,
                messageForPath(request, "Dữ liệu không hợp lệ", "Dữ liệu gửi lên không hợp lệ. Vui lòng kiểm tra lại."),
                request.getRequestURI(), details);
    }

    @ExceptionHandler({ConstraintViolationException.class, HandlerMethodValidationException.class})
    public ResponseEntity<ErrorResponse> handleMethodValidation(Exception ex, HttpServletRequest request) {
        return buildResponse(HttpStatus.BAD_REQUEST,
                messageForPath(request, "Dữ liệu không hợp lệ", "Dữ liệu gửi lên không hợp lệ. Vui lòng kiểm tra lại."),
                request.getRequestURI(), null);
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<ErrorResponse> handleUnreadableRequest(HttpMessageNotReadableException ex,
                                                                   HttpServletRequest request) {
        log.warn("Malformed request body: {}", ex.getMessage());
        return buildResponse(HttpStatus.BAD_REQUEST,
                messageForPath(request, "Dữ liệu không hợp lệ", "Nội dung gửi lên không đúng định dạng. Vui lòng kiểm tra lại."),
                request.getRequestURI(), null);
    }

    @ExceptionHandler(AccessDeniedException.class)
    public ResponseEntity<ErrorResponse> handleAccessDeniedException(AccessDeniedException ex, HttpServletRequest request) {
        log.warn("Access denied: {}", ex.getMessage());
        return buildResponse(HttpStatus.FORBIDDEN,
                messageForPath(request, "Bạn không được phép thực hiện thao tác này.", "Bạn không có quyền truy cập nội dung này."),
                request.getRequestURI(), null);
    }

    @ExceptionHandler(HttpRequestMethodNotSupportedException.class)
    public ResponseEntity<ErrorResponse> methodNotAllowed(HttpRequestMethodNotSupportedException ex,
                                                          HttpServletRequest request) {
        return buildResponse(HttpStatus.METHOD_NOT_ALLOWED, "Phương thức này không được hỗ trợ.", request.getRequestURI(), null);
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
        java.util.Map<String, String> details = new java.util.LinkedHashMap<>();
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
        return buildResponse(HttpStatus.INTERNAL_SERVER_ERROR,
                messageForPath(request, "Lỗi hệ thống không xác định", "Hệ thống gặp lỗi nội bộ. Vui lòng thử lại sau."),
                request.getRequestURI(), null);
    }

    private String messageForPath(HttpServletRequest request, String personalLibraryMessage, String catalogMessage) {
        return request.getRequestURI().startsWith("/api/learning-support/")
                ? personalLibraryMessage : catalogMessage;
    }

    private ResponseEntity<ErrorResponse> buildResponse(HttpStatus status, String message, String path, Map<String, String> details) {
        ErrorResponse response = new ErrorResponse(
                LocalDateTime.now(),
                status.value(),
                status.getReasonPhrase(),
                userFacing(status, message),
                path,
                details
        );
        return ResponseEntity.status(status).body(response);
    }

    private String userFacing(HttpStatus status, String message) {
        String resolved = VietnameseErrorMessages.userFacing(status.value(), message);
        if (!resolved.equals(message)) {
            log.warn("Replaced non-Vietnamese error message (status={}): {}", status.value(), message);
        }
        return resolved;
    }
}
