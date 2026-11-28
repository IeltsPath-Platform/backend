package com.ieltspath.user.application.usecase;

import com.ieltspath.events.user.PasswordChangedV1;
import com.ieltspath.user.application.command.ChangePasswordCommand;
import com.ieltspath.user.application.port.UserLock;
import com.ieltspath.user.application.port.AccessTokenRevocationStore;
import com.ieltspath.user.domain.aggregate.PasswordChangeAttempts;
import com.ieltspath.user.domain.aggregate.User;
import com.ieltspath.user.domain.exception.EmailNotVerifiedException;
import com.ieltspath.user.domain.exception.PasswordChangeException;
import com.ieltspath.user.domain.exception.PasswordNotConfiguredException;
import com.ieltspath.user.domain.exception.UserNotFoundException;
import com.ieltspath.user.domain.repository.PasswordChangeAttemptRepository;
import com.ieltspath.user.domain.repository.RefreshTokenRepository;
import com.ieltspath.user.domain.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.LocalDateTime;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Autowired;
import com.ieltspath.user.application.port.AuthMetrics;

@Service
@RequiredArgsConstructor
public class ChangePasswordUseCase {
    private final UserRepository users;
    private final RefreshTokenRepository refreshTokens;
    private final PasswordEncoder encoder;
    private final UserLock userLock;
    private final PasswordChangeAttemptRepository attemptsRepository;
    private final UserNoticeOutbox notices;
    private final PasswordPolicyService passwordPolicy;
    private final AccessTokenRevocationStore accessTokens;
    private final SessionRevocationOutbox sessionRevocations;
    private AuthAuditSupport authAudit;
    private AuthMetrics authMetrics;

    @Autowired
    void setAuthAudit(AuthAuditSupport authAudit) { this.authAudit = authAudit; }

    @Autowired
    void setAuthMetrics(AuthMetrics authMetrics) { this.authMetrics = authMetrics; }

    /**
     * A wrong password ends in an exception, and the failure it just counted must still be saved, so that exception
     * does not roll the transaction back. The per-user lock makes counting safe across service instances.
     */
    @Transactional(noRollbackFor = PasswordChangeException.class)
    public void execute(ChangePasswordCommand command) {
        if (com.ieltspath.user.domain.vo.PasswordPolicy.exceedsMaxBytes(command.newPassword())) {
            throw new IllegalArgumentException(com.ieltspath.user.domain.vo.PasswordPolicy.MESSAGE);
        }
        UUID userId = command.userId();
        userLock.lock(userId);
        LocalDateTime now = LocalDateTime.now();
        PasswordChangeAttempts attempts = attemptsRepository.findByUserId(userId)
                .orElseGet(() -> PasswordChangeAttempts.fresh(userId, now));
        if (attempts.isLocked(now)) {
            throw new PasswordChangeException("PASSWORD_ATTEMPTS_LIMITED",
                    "Đã nhập sai mật khẩu quá nhiều lần. Vui lòng thử lại sau 15 phút.", true);
        }
        User user = users.findById(userId).orElseThrow(() -> new UserNotFoundException("Không tìm thấy người dùng"));
        if (!user.isEmailVerified()) throw new EmailNotVerifiedException();
        if (user.getPasswordHash() == null || user.getPasswordHash().isBlank()) throw new PasswordNotConfiguredException();
        passwordPolicy.check(command.newPassword(), user.getEmail().value(), user.getFullName(),
                user.getPhoneNumber() == null ? null : user.getPhoneNumber().value());
        if (!encoder.matches(command.currentPassword(), user.getPasswordHash())) {
            attempts.recordFailure(now);
            attemptsRepository.save(attempts);
            throw new PasswordChangeException("CURRENT_PASSWORD_INVALID", "Mật khẩu hiện tại không chính xác");
        }
        if (encoder.matches(command.newPassword(), user.getPasswordHash())) {
            throw new PasswordChangeException("PASSWORD_UNCHANGED", "Mật khẩu mới phải khác mật khẩu hiện tại");
        }
        user.changePassword(encoder.encode(command.newPassword()));
        users.save(user);
        refreshTokens.revokeAllActiveForUser(userId, LocalDateTime.now(), "PASSWORD_CHANGE");
        accessTokens.revokeUser(userId, Instant.now());
        sessionRevocations.allSessions(userId, SessionRevocationOutbox.PASSWORD_CHANGE);
        attemptsRepository.deleteByUserId(userId);
        UUID eventId = UUID.randomUUID();
        notices.enqueue(eventId, userId, PasswordChangedV1.EVENT_TYPE, new PasswordChangedV1(eventId,
                PasswordChangedV1.EVENT_TYPE, Instant.now(), userId, user.getEmail().value(), user.getFullName()));
        if (authAudit != null) authAudit.record("PASSWORD_CHANGED", userId, null, java.util.Map.of());
        if (authMetrics != null) authMetrics.record("auth.password", "event", "change");
        if (authMetrics != null) authMetrics.record("auth.session.revoked", "reason", "PASSWORD_CHANGE");
    }
}
