package com.ieltspath.user.api.exception;

import com.ieltspath.user.domain.exception.AuthenticationFailedException;
import com.ieltspath.user.domain.exception.ConflictException;
import com.ieltspath.user.domain.exception.EmailAlreadyExistsException;
import com.ieltspath.user.domain.exception.EmailNotVerifiedException;
import com.ieltspath.user.domain.exception.InvalidActionTokenException;
import com.ieltspath.user.domain.exception.InvalidDataException;
import com.ieltspath.user.domain.exception.InvalidUserStatusException;
import com.ieltspath.user.domain.exception.LearnerProfileNotFoundException;
import com.ieltspath.user.domain.exception.OAuthIdentityNotFoundException;
import com.ieltspath.user.domain.exception.PhoneAlreadyExistsException;
import com.ieltspath.user.domain.exception.RoleNotFoundException;
import com.ieltspath.user.domain.exception.ResourceNotFoundException;
import com.ieltspath.user.domain.exception.SessionNotFoundException;
import com.ieltspath.user.domain.exception.UserNotFoundException;
import com.ieltspath.user.domain.exception.UserManagementRuleViolationException;
import com.ieltspath.user.domain.service.AdminManagementPolicy;
import com.ieltspath.user.domain.exception.PasswordChangeException;
import com.ieltspath.user.domain.exception.PasswordNotConfiguredException;
import com.ieltspath.user.domain.exception.WeakPasswordException;
import com.ieltspath.user.application.exception.AccountDeletionConfirmationException;
import com.ieltspath.user.application.exception.AvatarUploadRateLimitException;
import com.ieltspath.user.application.exception.LoginLimiterUnavailableException;
import com.ieltspath.user.application.exception.LoginRateLimitedException;
import com.ieltspath.user.application.exception.GoogleAccountConflictException;
import com.ieltspath.user.application.exception.GoogleEmailNotSupportedException;
import com.ieltspath.user.application.exception.GoogleSignInNotAllowedException;
import com.ieltspath.user.application.exception.GoogleSignInUnavailableException;
import com.ieltspath.user.application.exception.GoogleIdTokenInvalidException;
import com.ieltspath.user.application.exception.ReauthAccountMismatchException;
import com.ieltspath.user.application.exception.ReauthRequiredException;
import com.ieltspath.user.application.exception.PasswordAlreadySetException;
import com.ieltspath.user.application.exception.ReauthUnavailableException;
import com.ieltspath.commonstorage.UploadRejectedException;
import com.ieltspath.commonstorage.StorageException;
import com.ieltspath.commonsecurity.error.VietnameseErrorMessages;
import jakarta.servlet.http.HttpServletRequest;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.async.AsyncRequestNotUsableException;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.Map;

@Slf4j
@RestControllerAdvice
public class GlobalExceptionHandler {
    @ExceptionHandler(com.ieltspath.search.InvalidSearchException.class)
    ResponseEntity<ErrorResponse> handleInvalidSearch(com.ieltspath.search.InvalidSearchException exception, HttpServletRequest request) {
        return ResponseEntity.badRequest().body(errorBody(HttpStatus.BAD_REQUEST, exception.getMessage(), request,
                Map.of("code", exception.code()), exception.code()));
    }
    @ExceptionHandler(AsyncRequestNotUsableException.class)
    void handleClientAbort(AsyncRequestNotUsableException exception, HttpServletRequest request) {
        log.debug("Client disconnected before response completed path={} reason={}",
                request.getRequestURI(), exception.getMessage());
    }

    @ExceptionHandler({
            UserNotFoundException.class,
            ResourceNotFoundException.class,
            LearnerProfileNotFoundException.class,
            OAuthIdentityNotFoundException.class
    })
    ResponseEntity<ErrorResponse> handleNotFound(RuntimeException exception, HttpServletRequest request) {
        return error(HttpStatus.NOT_FOUND, exception.getMessage(), request, null);
    }

    @ExceptionHandler(SessionNotFoundException.class)
    ResponseEntity<ErrorResponse> handleSessionNotFound(SessionNotFoundException exception, HttpServletRequest request) {
        return ResponseEntity.status(HttpStatus.NOT_FOUND)
                .body(errorBody(HttpStatus.NOT_FOUND, exception.getMessage(), request, null, "SESSION_NOT_FOUND"));
    }

    @ExceptionHandler({EmailAlreadyExistsException.class, PhoneAlreadyExistsException.class,
            ConflictException.class, PasswordNotConfiguredException.class})
    ResponseEntity<ErrorResponse> handleConflict(RuntimeException exception, HttpServletRequest request) {
        return error(HttpStatus.CONFLICT, exception.getMessage(), request, null);
    }

    @ExceptionHandler(AccountDeletionConfirmationException.class)
    ResponseEntity<ErrorResponse> handleAccountDeletionConfirmation(AccountDeletionConfirmationException exception,
                                                                      HttpServletRequest request) {
        return ResponseEntity.status(HttpStatus.BAD_REQUEST)
                .body(errorBody(HttpStatus.BAD_REQUEST, exception.getMessage(), request,
                        Map.of("code", exception.getCode()), exception.getCode()));
    }

    @ExceptionHandler(PasswordChangeException.class)
    ResponseEntity<ErrorResponse> handlePasswordChange(PasswordChangeException exception, HttpServletRequest request) {
        HttpStatus status = exception.isRateLimited() ? HttpStatus.TOO_MANY_REQUESTS : HttpStatus.BAD_REQUEST;
        return ResponseEntity.status(status)
                .body(errorBody(status, exception.getMessage(), request,
                        Map.of("code", exception.getCode()), exception.getCode()));
    }

    @ExceptionHandler(WeakPasswordException.class)
    ResponseEntity<ErrorResponse> handleWeakPassword(WeakPasswordException exception, HttpServletRequest request) {
        return ResponseEntity.status(HttpStatus.BAD_REQUEST)
                .body(errorBody(HttpStatus.BAD_REQUEST, exception.getMessage(), request,
                        Map.of("reasons", String.join(",", exception.reasons())), "WEAK_PASSWORD"));
    }

    @ExceptionHandler(UploadRejectedException.class)
    ResponseEntity<ErrorResponse> handleUploadRejected(UploadRejectedException exception, HttpServletRequest request) {
        HttpStatus status = switch (exception.reason()) {
            case TOO_LARGE -> HttpStatus.PAYLOAD_TOO_LARGE;
            case TYPE_NOT_ALLOWED -> HttpStatus.UNSUPPORTED_MEDIA_TYPE;
            default -> HttpStatus.BAD_REQUEST;
        };
        String message = switch (exception.reason()) {
            case EMPTY -> "Chưa chọn ảnh đại diện";
            case TOO_LARGE -> "Ảnh đại diện không được vượt quá 2 MB";
            case TYPE_NOT_ALLOWED -> "Chỉ chấp nhận ảnh JPEG, PNG hoặc WebP";
            case CONTENT_MISMATCH -> "Nội dung ảnh không khớp với định dạng đã khai báo";
        };
        return error(status, message, request, null);
    }

    @ExceptionHandler(org.springframework.web.multipart.MaxUploadSizeExceededException.class)
    ResponseEntity<ErrorResponse> handleMaxUploadSize(Exception exception, HttpServletRequest request) {
        return error(HttpStatus.PAYLOAD_TOO_LARGE, "Ảnh đại diện không được vượt quá 2 MB", request, null);
    }

    @ExceptionHandler(StorageException.class)
    ResponseEntity<ErrorResponse> handleStorage(StorageException exception, HttpServletRequest request) {
        log.error("Avatar storage failed operation={} reason={} ref={}", exception.operation(), exception.reason(), exception.ref());
        return error(HttpStatus.SERVICE_UNAVAILABLE, "Kho ảnh tạm thời không khả dụng", request, null);
    }

    @ExceptionHandler(AvatarUploadRateLimitException.class)
    ResponseEntity<ErrorResponse> handleAvatarRateLimit(AvatarUploadRateLimitException exception, HttpServletRequest request) {
        return error(HttpStatus.TOO_MANY_REQUESTS, exception.getMessage(), request, null);
    }

    @ExceptionHandler(UserManagementRuleViolationException.class)
    ResponseEntity<ErrorResponse> handleUserManagementRule(UserManagementRuleViolationException exception,
                                                           HttpServletRequest request) {
        HttpStatus status = switch (exception.getCode()) {
            case "ROLE_CONFLICT" -> HttpStatus.UNPROCESSABLE_ENTITY;
            // The actor may not act on this account at all, whatever its state.
            case AdminManagementPolicy.ROLE_CHANGE_ROOT_ONLY, AdminManagementPolicy.ADMIN_GRANT_ROOT_ONLY,
                 AdminManagementPolicy.PEER_ADMIN_PROTECTED, AdminManagementPolicy.ROOT_ADMIN_PROTECTED ->
                    HttpStatus.FORBIDDEN;
            default -> HttpStatus.CONFLICT;
        };
        return error(status, exception.getMessage(), request, Map.of("code", exception.getCode()));
    }

    @ExceptionHandler(AuthenticationFailedException.class)
    ResponseEntity<ErrorResponse> handleAuthenticationFailed(AuthenticationFailedException exception, HttpServletRequest request) {
        return error(HttpStatus.UNAUTHORIZED, exception.getMessage(), request, null);
    }

    @ExceptionHandler(GoogleIdTokenInvalidException.class)
    ResponseEntity<ErrorResponse> handleInvalidGoogleToken(GoogleIdTokenInvalidException exception, HttpServletRequest request) {
        return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                .body(errorBody(HttpStatus.UNAUTHORIZED, exception.getMessage(), request, null, "GOOGLE_ID_TOKEN_INVALID"));
    }

    @ExceptionHandler(ReauthRequiredException.class)
    ResponseEntity<ErrorResponse> handleReauthRequired(ReauthRequiredException exception, HttpServletRequest request) {
        return ResponseEntity.status(HttpStatus.FORBIDDEN)
                .body(errorBody(HttpStatus.FORBIDDEN, exception.getMessage(), request, null, "REAUTH_REQUIRED"));
    }

    @ExceptionHandler(ReauthAccountMismatchException.class)
    ResponseEntity<ErrorResponse> handleReauthAccountMismatch(ReauthAccountMismatchException exception,
                                                               HttpServletRequest request) {
        return ResponseEntity.status(HttpStatus.FORBIDDEN)
                .body(errorBody(HttpStatus.FORBIDDEN, exception.getMessage(), request, null, "REAUTH_ACCOUNT_MISMATCH"));
    }

    @ExceptionHandler(PasswordAlreadySetException.class)
    ResponseEntity<ErrorResponse> handlePasswordAlreadySet(PasswordAlreadySetException exception,
                                                            HttpServletRequest request) {
        return ResponseEntity.status(HttpStatus.CONFLICT)
                .body(errorBody(HttpStatus.CONFLICT, exception.getMessage(), request, null, "PASSWORD_ALREADY_SET"));
    }

    @ExceptionHandler(ReauthUnavailableException.class)
    ResponseEntity<ErrorResponse> handleReauthUnavailable(ReauthUnavailableException exception,
                                                            HttpServletRequest request) {
        return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE)
                .body(errorBody(HttpStatus.SERVICE_UNAVAILABLE, exception.getMessage(), request, null, "REAUTH_UNAVAILABLE"));
    }

    @ExceptionHandler({GoogleSignInNotAllowedException.class, GoogleEmailNotSupportedException.class})
    ResponseEntity<ErrorResponse> handleGoogleForbidden(RuntimeException exception, HttpServletRequest request) {
        String code = exception instanceof GoogleSignInNotAllowedException
                ? "GOOGLE_SIGNIN_NOT_ALLOWED" : "GOOGLE_EMAIL_NOT_SUPPORTED";
        String message = exception instanceof GoogleSignInNotAllowedException
                ? "Tài khoản này không thể đăng nhập bằng Google"
                : "Email Google này chưa được hỗ trợ";
        return ResponseEntity.status(HttpStatus.FORBIDDEN)
                .body(errorBody(HttpStatus.FORBIDDEN, message, request, null, code));
    }

    @ExceptionHandler(GoogleAccountConflictException.class)
    ResponseEntity<ErrorResponse> handleGoogleConflict(GoogleAccountConflictException exception,
                                                        HttpServletRequest request) {
        return ResponseEntity.status(HttpStatus.CONFLICT)
                .body(errorBody(HttpStatus.CONFLICT, "Tài khoản đã liên kết với một Google khác", request,
                        null, "GOOGLE_ACCOUNT_CONFLICT"));
    }

    @ExceptionHandler(GoogleSignInUnavailableException.class)
    ResponseEntity<ErrorResponse> handleGoogleUnavailable(GoogleSignInUnavailableException exception,
                                                          HttpServletRequest request) {
        return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE)
                .body(errorBody(HttpStatus.SERVICE_UNAVAILABLE, "Đăng nhập Google tạm thời không khả dụng",
                        request, null, "GOOGLE_SIGNIN_UNAVAILABLE"));
    }

    @ExceptionHandler(EmailNotVerifiedException.class)
    ResponseEntity<ErrorResponse> handleEmailNotVerified(EmailNotVerifiedException exception, HttpServletRequest request) {
        return ResponseEntity.status(HttpStatus.FORBIDDEN)
                .body(errorBody(HttpStatus.FORBIDDEN, exception.getMessage(), request, null, "EMAIL_NOT_VERIFIED"));
    }

    @ExceptionHandler(LoginRateLimitedException.class)
    ResponseEntity<ErrorResponse> handleLoginRateLimited(LoginRateLimitedException exception, HttpServletRequest request) {
        long retryAfter = Math.max(1, exception.retryAfter().toSeconds());
        return ResponseEntity.status(HttpStatus.TOO_MANY_REQUESTS)
                .header(HttpHeaders.RETRY_AFTER, Long.toString(retryAfter))
                .body(errorBody(HttpStatus.TOO_MANY_REQUESTS, exception.getMessage(), request, null, "LOGIN_RATE_LIMITED"));
    }

    @ExceptionHandler(LoginLimiterUnavailableException.class)
    ResponseEntity<ErrorResponse> handleLoginLimiterUnavailable(LoginLimiterUnavailableException exception,
                                                                 HttpServletRequest request) {
        return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE)
                .body(errorBody(HttpStatus.SERVICE_UNAVAILABLE,
                        "Đăng nhập tạm thời không khả dụng. Vui lòng thử lại sau.", request,
                        Map.of("code", "LOGIN_TEMPORARILY_UNAVAILABLE"), "LOGIN_TEMPORARILY_UNAVAILABLE"));
    }

    @ExceptionHandler(AccessDeniedException.class)
    ResponseEntity<ErrorResponse> handleAccessDenied(AccessDeniedException exception, HttpServletRequest request) {
        return ResponseEntity.status(HttpStatus.FORBIDDEN)
                .body(errorBody(HttpStatus.FORBIDDEN, "Bạn không có quyền thực hiện thao tác này.", request,
                        null, "FORBIDDEN"));
    }

    @ExceptionHandler({
            RoleNotFoundException.class,
            InvalidUserStatusException.class,
            InvalidActionTokenException.class,
            IllegalArgumentException.class,
            IllegalStateException.class
    })
    ResponseEntity<ErrorResponse> handleBadRequest(RuntimeException exception, HttpServletRequest request) {
        return error(HttpStatus.BAD_REQUEST, exception.getMessage(), request, null);
    }

    @ExceptionHandler(InvalidDataException.class)
    ResponseEntity<ErrorResponse> handleInvalidData(InvalidDataException exception, HttpServletRequest request) {
        return error(HttpStatus.BAD_REQUEST, "Dữ liệu không hợp lệ", request, null);
    }

    @ExceptionHandler({HttpMessageNotReadableException.class, MissingServletRequestParameterException.class,
            org.springframework.web.multipart.support.MissingServletRequestPartException.class,
            MethodArgumentTypeMismatchException.class})
    ResponseEntity<ErrorResponse> handleMalformedRequest(Exception exception, HttpServletRequest request) {
        // A request that cannot be read is the sender's mistake, whatever the path.
        return error(HttpStatus.BAD_REQUEST, "Dữ liệu không hợp lệ", request, null);
    }

    @ExceptionHandler(HttpRequestMethodNotSupportedException.class)
    ResponseEntity<ErrorResponse> handleMethodNotAllowed(HttpRequestMethodNotSupportedException exception,
                                                         HttpServletRequest request) {
        return error(HttpStatus.METHOD_NOT_ALLOWED, "Phương thức này không được hỗ trợ.", request, null);
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    ResponseEntity<ErrorResponse> handleValidation(MethodArgumentNotValidException exception, HttpServletRequest request) {
        Map<String, String> details = new LinkedHashMap<>();
        exception.getBindingResult().getFieldErrors().forEach(fieldError ->
                details.put(fieldError.getField(), fieldError.getDefaultMessage())
        );
        return error(HttpStatus.BAD_REQUEST, "Dữ liệu không hợp lệ", request, details);
    }

    @ExceptionHandler(Exception.class)
    ResponseEntity<ErrorResponse> handleUnexpected(Exception exception, HttpServletRequest request) {
        log.error("Unexpected exception", exception);
        return error(HttpStatus.INTERNAL_SERVER_ERROR, "Lỗi hệ thống không xác định", request, null);
    }

    private ResponseEntity<ErrorResponse> error(
            HttpStatus status,
            String message,
            HttpServletRequest request,
            Map<String, String> details
    ) {
        return ResponseEntity.status(status).body(errorBody(status, message, request, details, null));
    }

    private ErrorResponse errorBody(HttpStatus status, String message, HttpServletRequest request,
                                    Map<String, String> details, String code) {
        String userFacing = VietnameseErrorMessages.userFacing(status.value(), message);
        if (!userFacing.equals(message)) {
            log.warn("Replaced non-Vietnamese error message (status={}): {}", status.value(), message);
        }
        return new ErrorResponse(
                LocalDateTime.now(),
                status.value(),
                reasonPhrase(status),
                userFacing,
                request.getRequestURI(),
                details,
                code
        );
    }

    private String reasonPhrase(HttpStatus status) {
        return switch (status) {
            case BAD_REQUEST -> "Yêu cầu không hợp lệ";
            case UNAUTHORIZED -> "Chưa xác thực";
            case NOT_FOUND -> "Không tìm thấy";
            case CONFLICT -> "Xung đột dữ liệu";
            case SERVICE_UNAVAILABLE -> "Dịch vụ tạm thời không khả dụng";
            case INTERNAL_SERVER_ERROR -> "Lỗi hệ thống";
            default -> status.getReasonPhrase();
        };
    }
}
