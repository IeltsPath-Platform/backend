package com.ieltspath.user.application.usecase;

import com.ieltspath.user.domain.aggregate.User;
import com.ieltspath.user.domain.service.AdminManagementPolicy;
import com.ieltspath.user.domain.exception.UserNotFoundException;
import com.ieltspath.user.domain.exception.UserManagementRuleViolationException;
import com.ieltspath.user.domain.repository.UserRepository;
import com.ieltspath.user.domain.vo.RoleName;
import com.ieltspath.user.domain.vo.UserStatus;
import com.ieltspath.user.application.port.UserLock;
import com.ieltspath.user.application.port.AccessTokenRevocationStore;
import java.time.Instant;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;
import com.ieltspath.user.domain.repository.RefreshTokenRepository;
import java.time.LocalDateTime;

@Service
@RequiredArgsConstructor
public class DeleteUserUseCase {
    private final UserRepository userRepository;
    private final UserLock userLock;
    private final RefreshTokenRepository refreshTokens;
    private final AccessTokenRevocationStore accessTokens;
    private final SessionRevocationOutbox sessionRevocations;

    @Transactional
    public User execute(UUID id, UUID actorId) {
        var activeAdminIds = userRepository.lockActiveAdminUserIds();
        // Lock before the first read; a copy read earlier stays cached and could overwrite a concurrent deletion.
        userLock.lock(id);
        User user = userRepository.findById(id)
                .orElseThrow(() -> new UserNotFoundException("Không tìm thấy người dùng: " + id));
        // A self-deleted account is already gone; turning it into INACTIVE would undo the deletion.
        if (user.getStatus() == UserStatus.DELETED) {
            return user;
        }
        if (id.equals(actorId)) {
            throw new UserManagementRuleViolationException(
                    "SELF_ACCOUNT_CHANGE", "Quản trị viên không thể tự vô hiệu hóa tài khoản của mình.");
        }
        boolean actorIsRoot = userRepository.findById(actorId).map(User::isRootAdmin).orElse(false);
        AdminManagementPolicy.requireCanManageAccount(actorIsRoot, user);
        boolean activeAdmin = user.getStatus() == UserStatus.ACTIVE
                && user.getRoles().stream().anyMatch(role -> role.getName() == RoleName.ADMIN);
        if (activeAdmin && activeAdminIds.size() <= 1) {
            throw new UserManagementRuleViolationException("LAST_ADMIN", "Không thể vô hiệu hóa quản trị viên đang hoạt động cuối cùng.");
        }
        user.deactivate();
        User saved = userRepository.save(user);
        refreshTokens.revokeAllActiveForUser(user.getId(), LocalDateTime.now(), "ADMIN");
        accessTokens.revokeUser(user.getId(), Instant.now());
        sessionRevocations.allSessions(user.getId(), SessionRevocationOutbox.ADMIN);
        return saved;
    }
}
