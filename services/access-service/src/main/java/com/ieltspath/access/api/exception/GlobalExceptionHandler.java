package com.ieltspath.access.api.exception;

import com.ieltspath.events.messaging.InvalidDeadLetterBatchException;
import com.ieltspath.events.messaging.UnknownDeadLetterQueueException;
import com.ieltspath.access.domain.exception.*;
import com.ieltspath.access.application.exception.InvalidIdempotencyKeyException;
import com.ieltspath.access.application.exception.KeyDistributionException;
import com.ieltspath.commonresilience.DownstreamUnavailableException;
import com.ieltspath.commonsecurity.error.VietnameseErrorMessages;
import jakarta.servlet.http.HttpServletRequest;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.bind.MissingRequestHeaderException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.servlet.resource.NoResourceFoundException;
import org.springframework.web.context.request.async.AsyncRequestNotUsableException;

import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.Map;

@RestControllerAdvice
public class GlobalExceptionHandler {
    @ExceptionHandler(com.ieltspath.search.InvalidSearchException.class)
    public ResponseEntity<ErrorResponse> invalidSearch(com.ieltspath.search.InvalidSearchException ex,HttpServletRequest request){
        return buildResponse(HttpStatus.BAD_REQUEST,ex.getMessage(),request.getRequestURI(),Map.of("code",ex.code()),ex.code());
    }

    private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    /** The client left before the response was written (reload, navigation, abort): there is nobody to answer. */
    @ExceptionHandler(AsyncRequestNotUsableException.class)
    void handleClientAbort(HttpServletRequest request) {
        log.debug("Client disconnected before response completed path={}", request.getRequestURI());
    }

    @ExceptionHandler(UnknownDeadLetterQueueException.class)
    public ResponseEntity<ErrorResponse> handleUnknownDeadLetterQueue(UnknownDeadLetterQueueException ex, HttpServletRequest request) {
        return buildResponse(HttpStatus.NOT_FOUND, ex.getMessage(), request.getRequestURI(),
                java.util.Map.of("code", "UNKNOWN_DEAD_LETTER_QUEUE"));
    }

    @ExceptionHandler(com.ieltspath.events.messaging.DeadLetterReplayStoppedException.class)
    public ResponseEntity<ErrorResponse> handleReplayStopped(com.ieltspath.events.messaging.DeadLetterReplayStoppedException e,
                                                             HttpServletRequest request) {
        log.error("Dead-letter replay stopped part way", e);
        java.util.Map<String, String> details = new java.util.LinkedHashMap<>();
        details.put("code", "DEAD_LETTER_REPLAY_STOPPED");
        details.put("moved", String.valueOf(e.moved()));
        if (e.remaining() != null) {
            details.put("remaining", String.valueOf(e.remaining()));
        }
        return buildResponse(HttpStatus.SERVICE_UNAVAILABLE,
                "Chạy lại bị dừng giữa chừng: đã gửi lại " + e.moved() + " tin. Hãy kiểm tra RabbitMQ rồi chạy lại phần còn lại.",
                request.getRequestURI(), details);
    }

    @ExceptionHandler(InvalidDeadLetterBatchException.class)
    public ResponseEntity<ErrorResponse> handleInvalidDeadLetterBatch(InvalidDeadLetterBatchException ex, HttpServletRequest request) {
        return buildResponse(HttpStatus.BAD_REQUEST, ex.getMessage(), request.getRequestURI(),
                java.util.Map.of("code", "INVALID_DEAD_LETTER_BATCH"));
    }
    @ExceptionHandler({
        PlanNotFoundException.class,
        KeyProductNotFoundException.class
    })
    public ResponseEntity<ErrorResponse> handleNotFound(RuntimeException ex, HttpServletRequest request) {
        log.warn("Resource not found: {}", ex.getMessage());
        return buildResponse(HttpStatus.NOT_FOUND, ex.getMessage(), request.getRequestURI(), null);
    }

    /**
     * A code the learner typed that cannot be used. A key nobody has handed out yet gets the same answer as a code that
     * does not exist, so the response never says that such a key is real.
     */
    @ExceptionHandler({ActivationKeyNotFoundException.class, KeyNotIssuedException.class})
    public ResponseEntity<ErrorResponse> handleKeyNotFound(RuntimeException ex, HttpServletRequest request) {
        log.warn("Activation key not usable: {}", ex.getClass().getSimpleName());
        return buildResponse(HttpStatus.NOT_FOUND, "Mã kích hoạt không hợp lệ", request.getRequestURI(), null, "KEY_NOT_FOUND");
    }

    @ExceptionHandler(KeyDistributionException.class)
    public ResponseEntity<ErrorResponse> handleKeyDistribution(KeyDistributionException ex, HttpServletRequest request) {
        return buildResponse(statusOf(ex.kind()), ex.getMessage(), request.getRequestURI(), ex.details(), ex.code());
    }

    private static HttpStatus statusOf(KeyDistributionException.Kind kind) {
        return switch (kind) {
            case INVALID -> HttpStatus.BAD_REQUEST;
            case NOT_FOUND -> HttpStatus.NOT_FOUND;
            case CONFLICT -> HttpStatus.CONFLICT;
            case REJECTED -> HttpStatus.UNPROCESSABLE_ENTITY;
            case UNAVAILABLE -> HttpStatus.SERVICE_UNAVAILABLE;
        };
    }

    @ExceptionHandler(DownstreamUnavailableException.class)
    public ResponseEntity<ErrorResponse> handleDownstreamUnavailable(DownstreamUnavailableException ex,
                                                                      HttpServletRequest request) {
        log.warn("Downstream service unavailable: {}", ex.getMessage());
        return buildResponse(HttpStatus.SERVICE_UNAVAILABLE, "Chưa lấy được danh sách nhân viên bán hàng, vui lòng thử lại.",
                request.getRequestURI(), null, "USER_SERVICE_UNAVAILABLE");
    }

    @ExceptionHandler(EmailNotVerifiedException.class)
    public ResponseEntity<ErrorResponse> handleEmailNotVerified(EmailNotVerifiedException ex, HttpServletRequest request) {
        return buildResponse(HttpStatus.FORBIDDEN, ex.getMessage(), request.getRequestURI(), null);
    }

    @ExceptionHandler({
        KeyAlreadyRedeemedException.class,
        KeyExpiredException.class,
        KeyRevokedException.class,
        InvalidKeyOperationException.class,
        PointBalanceLimitException.class,
        IllegalArgumentException.class
    })
    public ResponseEntity<ErrorResponse> handleBadRequest(RuntimeException ex, HttpServletRequest request) {
        log.warn("Bad request: {}", ex.getMessage());
        return buildResponse(HttpStatus.BAD_REQUEST, ex.getMessage(), request.getRequestURI(), null, keyErrorCode(ex));
    }

    /** A stable code for a refused key and for the wallet limit; other bad requests carry none. */
    private static String keyErrorCode(RuntimeException ex) {
        if (ex instanceof KeyAlreadyRedeemedException) return "KEY_ALREADY_REDEEMED";
        if (ex instanceof KeyExpiredException) return "KEY_EXPIRED";
        if (ex instanceof KeyRevokedException) return "KEY_REVOKED";
        if (ex instanceof PointBalanceLimitException) return "POINT_BALANCE_LIMIT";
        return null;
    }

    @ExceptionHandler({
        InsufficientPointsException.class,
        InsufficientCreditsException.class
    })
    public ResponseEntity<ErrorResponse> handlePaymentRequired(RuntimeException ex, HttpServletRequest request) {
        // The exception text names the user and the balance for the log; the client gets a plain sentence and a stable code.
        log.warn("Insufficient quota/points: {}", ex.getMessage());
        boolean points = ex instanceof InsufficientPointsException;
        return buildResponse(HttpStatus.PAYMENT_REQUIRED,
                points ? "Số điểm của bạn không đủ để thực hiện thao tác này."
                        : "Bạn đã hết lượt chấm bài với giáo viên.",
                request.getRequestURI(), null, points ? "INSUFFICIENT_POINTS" : "INSUFFICIENT_CREDITS");
    }

    @ExceptionHandler(DuplicateIdempotencyException.class)
    public ResponseEntity<ErrorResponse> handleDuplicate(DuplicateIdempotencyException ex, HttpServletRequest request) {
        log.warn("Duplicate request: {}", ex.getMessage());
        return buildResponse(HttpStatus.CONFLICT, ex.getMessage(), request.getRequestURI(), null);
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ErrorResponse> handleValidation(MethodArgumentNotValidException ex, HttpServletRequest request) {
        Map<String, String> details = new HashMap<>();
        for (FieldError error : ex.getBindingResult().getFieldErrors()) {
            details.put(error.getField(), error.getDefaultMessage());
        }
        return buildResponse(HttpStatus.BAD_REQUEST, "Dữ liệu không hợp lệ", request.getRequestURI(), details);
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<ErrorResponse> handleUnreadableRequest(HttpMessageNotReadableException ex,
                                                                   HttpServletRequest request) {
        return buildResponse(HttpStatus.BAD_REQUEST, "Nội dung gửi lên không đọc được", request.getRequestURI(), null);
    }

    /** A query parameter that is missing or cannot be read is the caller's mistake, not a server error. */
    @ExceptionHandler({MissingServletRequestParameterException.class, MethodArgumentTypeMismatchException.class})
    public ResponseEntity<ErrorResponse> handleInvalidParameter(Exception ex, HttpServletRequest request) {
        return buildResponse(HttpStatus.BAD_REQUEST, "Dữ liệu gửi lên không hợp lệ", request.getRequestURI(), null);
    }

    @ExceptionHandler(HttpRequestMethodNotSupportedException.class)
    public ResponseEntity<ErrorResponse> handleMethodNotAllowed(HttpRequestMethodNotSupportedException ex,
                                                                HttpServletRequest request) {
        return buildResponse(HttpStatus.METHOD_NOT_ALLOWED, "Phương thức này không được hỗ trợ.",
                request.getRequestURI(), null);
    }

    @ExceptionHandler(MissingRequestHeaderException.class)
    public ResponseEntity<ErrorResponse> handleMissingHeader(MissingRequestHeaderException ex,
                                                              HttpServletRequest request) {
        if (!"Idempotency-Key".equals(ex.getHeaderName())) {
            return buildResponse(HttpStatus.BAD_REQUEST, ex.getMessage(), request.getRequestURI(), null);
        }
        return ResponseEntity.badRequest().body(new ErrorResponse(LocalDateTime.now(), 400, "Bad Request",
                "Thiếu mã chống gửi trùng (Idempotency-Key)", request.getRequestURI(), null, "IDEMPOTENCY_KEY_REQUIRED"));
    }

    @ExceptionHandler(InvalidIdempotencyKeyException.class)
    public ResponseEntity<ErrorResponse> handleInvalidIdempotencyKey(InvalidIdempotencyKeyException ex,
                                                                      HttpServletRequest request) {
        return ResponseEntity.badRequest().body(new ErrorResponse(LocalDateTime.now(), 400, "Bad Request",
                ex.getMessage(), request.getRequestURI(), null, "IDEMPOTENCY_KEY_REQUIRED"));
    }

    @ExceptionHandler(PointsActorMismatchException.class)
    public ResponseEntity<ErrorResponse> handleActorMismatch(PointsActorMismatchException ex, HttpServletRequest request) {
        log.warn("Rejected point operation for another user");
        return buildResponse(HttpStatus.FORBIDDEN, ex.getMessage(), request.getRequestURI(), null);
    }

    @ExceptionHandler(AccessDeniedException.class)
    public ResponseEntity<ErrorResponse> handleAccessDenied(AccessDeniedException ex, HttpServletRequest request) {
        log.warn("Access denied: {}", ex.getMessage());
        return buildResponse(HttpStatus.FORBIDDEN, "Không có quyền truy cập", request.getRequestURI(), null);
    }

    @ExceptionHandler(NoResourceFoundException.class)
    public ResponseEntity<ErrorResponse> handleNoRoute(NoResourceFoundException ex, HttpServletRequest request) {
        return buildResponse(HttpStatus.NOT_FOUND, "Không tìm thấy đường dẫn", request.getRequestURI(), null);
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<ErrorResponse> handleGeneric(Exception ex, HttpServletRequest request) {
        log.error("Unhandled exception processing request: {}", request.getRequestURI(), ex);
        return buildResponse(HttpStatus.INTERNAL_SERVER_ERROR, "Đã xảy ra lỗi hệ thống", request.getRequestURI(), null);
    }

    private ResponseEntity<ErrorResponse> buildResponse(HttpStatus status, String message, String path, Map<String, String> details) {
        return buildResponse(status, message, path, details, null);
    }

    /** Every message a client reads is Vietnamese; an English one is logged and replaced by the sentence for its status. */
    private ResponseEntity<ErrorResponse> buildResponse(HttpStatus status, String message, String path,
                                                        Map<String, String> details, String code) {
        String userMessage = VietnameseErrorMessages.userFacing(status.value(), message);
        if (!userMessage.equals(message)) {
            log.warn("Replaced a non-Vietnamese error message for status {}: {}", status.value(), message);
        }
        ErrorResponse response = new ErrorResponse(
                LocalDateTime.now(),
                status.value(),
                status.getReasonPhrase(),
                userMessage,
                path,
                details,
                code
        );
        return ResponseEntity.status(status).body(response);
    }
}
