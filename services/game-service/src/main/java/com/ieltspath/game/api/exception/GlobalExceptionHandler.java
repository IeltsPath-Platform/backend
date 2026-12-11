package com.ieltspath.game.api.exception;

import com.ieltspath.commonsecurity.error.VietnameseErrorMessages;
import com.ieltspath.game.domain.exception.GameMatchNotFoundException;
import com.ieltspath.game.domain.exception.GameRoomNotFoundException;
import com.ieltspath.game.domain.exception.GameSessionNotFoundException;
import com.ieltspath.game.domain.exception.InvalidGameRoomStateException;
import com.ieltspath.game.domain.exception.InvalidGameSessionStateException;

import jakarta.servlet.http.HttpServletRequest;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.client.RestClientException;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.servlet.NoHandlerFoundException;
import org.springframework.web.servlet.resource.NoResourceFoundException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.web.context.request.async.AsyncRequestNotUsableException;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;

@RestControllerAdvice
public class GlobalExceptionHandler {
    private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);
    /** The client left before the response was written (reload, navigation, abort): there is nobody to answer. */
    @ExceptionHandler(AsyncRequestNotUsableException.class)
    void handleClientAbort(HttpServletRequest request) {
        log.debug("Client disconnected before response completed path={}", request.getRequestURI());
    }

    @ExceptionHandler(com.ieltspath.game.domain.exception.SoloGameplayException.class)
    public ResponseEntity<java.util.Map<String, Object>> soloError(
            com.ieltspath.game.domain.exception.SoloGameplayException e,
            HttpServletRequest request) {
        var body = new java.util.LinkedHashMap<String, Object>();
        body.put("timestamp", Instant.now());
        body.put("status", e.status());
        body.put("error", HttpStatus.valueOf(e.status()).getReasonPhrase());
        body.put("code", e.code());
        body.put("message", VietnameseErrorMessages.userFacing(e.status(), e.getMessage()));
        body.put("path", request.getRequestURI());
        body.put("details", e instanceof com.ieltspath.game.domain.exception.NotEnoughWordsException shortage
                ? java.util.Map.of("available", shortage.available()) : null);
        return ResponseEntity.status(e.status()).body(body);
    }

    @ExceptionHandler(com.ieltspath.game.domain.exception.GameRoomForbiddenException.class)
    public ResponseEntity<ErrorResponse> roomForbidden(
            RuntimeException exception, HttpServletRequest request) {
        return error(HttpStatus.FORBIDDEN, exception.getMessage(), request, null);
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<ErrorResponse> malformedRequest(
            HttpMessageNotReadableException exception, HttpServletRequest request) {
        return error(HttpStatus.BAD_REQUEST, "Dữ liệu gửi lên không hợp lệ", request, null);
    }

    @ExceptionHandler({
        GameSessionNotFoundException.class,
        GameRoomNotFoundException.class,
        GameMatchNotFoundException.class
    })
    public ResponseEntity<ErrorResponse> notFound(
            RuntimeException exception, HttpServletRequest request) {
        if (exception instanceof GameRoomNotFoundException roomNotFound) {
            log.debug("Game room not found roomRef={}", roomNotFound.roomRef());
        }
        return error(HttpStatus.NOT_FOUND, exception.getMessage(), request, null);
    }

    @ExceptionHandler({
        InvalidGameSessionStateException.class,
        InvalidGameRoomStateException.class,
        IllegalArgumentException.class
    })
    public ResponseEntity<ErrorResponse> badRequest(
            RuntimeException exception, HttpServletRequest request) {
        return error(HttpStatus.BAD_REQUEST, exception.getMessage(), request, null);
    }

    @ExceptionHandler({IllegalStateException.class, DataIntegrityViolationException.class})
    public ResponseEntity<ErrorResponse> conflict(
            RuntimeException exception, HttpServletRequest request) {
        return error(
                HttpStatus.CONFLICT, "Trạng thái trò chơi không cho phép thao tác này", request, null);
    }

    @ExceptionHandler(RestClientException.class)
    public ResponseEntity<ErrorResponse> contentUnavailable(
            RestClientException exception, HttpServletRequest request) {
        return error(HttpStatus.SERVICE_UNAVAILABLE,
                "Chưa tải được nội dung trò chơi, vui lòng thử lại sau", request, null);
    }

    @ExceptionHandler(HttpRequestMethodNotSupportedException.class)
    public ResponseEntity<ErrorResponse> methodNotAllowed(
            HttpRequestMethodNotSupportedException exception, HttpServletRequest request) {
        return error(HttpStatus.METHOD_NOT_ALLOWED, "Phương thức này không được hỗ trợ.", request, null);
    }

    @ExceptionHandler({NoResourceFoundException.class, NoHandlerFoundException.class})
    public ResponseEntity<ErrorResponse> resourceNotFound(
            Exception exception, HttpServletRequest request) {
        return error(HttpStatus.NOT_FOUND, "Không tìm thấy tài nguyên yêu cầu.", request, null);
    }

    /** A query parameter that is missing or cannot be read is the caller's mistake, not a server error. */
    @ExceptionHandler({MissingServletRequestParameterException.class, MethodArgumentTypeMismatchException.class})
    public ResponseEntity<ErrorResponse> invalidParameter(Exception exception, HttpServletRequest request) {
        return error(HttpStatus.BAD_REQUEST, "Dữ liệu gửi lên không hợp lệ", request, null);
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ErrorResponse> validation(
            MethodArgumentNotValidException exception, HttpServletRequest request) {
        Map<String, String> details = new LinkedHashMap<>();
        exception
                .getBindingResult()
                .getFieldErrors()
                .forEach(
                        fieldError ->
                                details.put(fieldError.getField(), fieldError.getDefaultMessage()));
        return error(HttpStatus.BAD_REQUEST, "Dữ liệu gửi lên không hợp lệ", request, details);
    }

    @ExceptionHandler(AccessDeniedException.class)
    public ResponseEntity<ErrorResponse> accessDenied(
            AccessDeniedException exception, HttpServletRequest request) {
        return error(HttpStatus.FORBIDDEN, "Bạn không có quyền truy cập tài nguyên này.", request, null);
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
    public ResponseEntity<ErrorResponse> unexpected(
            Exception exception, HttpServletRequest request) {
        log.error("Unhandled exception processing request: {}", request.getRequestURI(), exception);
        return error(
                HttpStatus.INTERNAL_SERVER_ERROR, "Hệ thống gặp lỗi, vui lòng thử lại sau", request, null);
    }

    private ResponseEntity<ErrorResponse> error(
            HttpStatus status,
            String message,
            HttpServletRequest request,
            Map<String, String> details) {
        String userMessage = VietnameseErrorMessages.userFacing(status.value(), message);
        if (!userMessage.equals(message)) {
            log.warn("Error message without Vietnamese text replaced for the client: status={} path={} message={}",
                    status.value(), request.getRequestURI(), message);
        }
        return ResponseEntity.status(status)
                .body(
                        new ErrorResponse(
                                Instant.now(),
                                status.value(),
                                status.getReasonPhrase(),
                                userMessage,
                                request.getRequestURI(),
                                details));
    }
}
