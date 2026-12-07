package com.ieltspath.user.application.usecase;

import com.ieltspath.user.application.command.AssignRoleCommand;
import com.ieltspath.user.domain.aggregate.Role;
import com.ieltspath.user.domain.aggregate.User;
import com.ieltspath.user.domain.exception.RoleNotFoundException;
import com.ieltspath.user.domain.exception.UserNotFoundException;
import com.ieltspath.user.domain.exception.UserManagementRuleViolationException;
import com.ieltspath.user.domain.repository.RoleRepository;
import com.ieltspath.user.domain.repository.UserRepository;
import com.ieltspath.user.domain.service.AdminManagementPolicy;
import com.ieltspath.user.domain.service.RoleAssignmentPolicy;
import com.ieltspath.user.domain.vo.RoleName;
import com.ieltspath.user.domain.vo.UserStatus;
import com.ieltspath.user.application.port.UserLock;
import com.ieltspath.user.application.port.AccessTokenRevocationStore;
import java.time.Instant;
import com.ieltspath.user.domain.repository.RefreshTokenRepository;
import java.time.LocalDateTime;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.HashSet;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.beans.factory.annotation.Autowired;
import com.ieltspath.user.application.port.AuthMetrics;

@Service
@RequiredArgsConstructor
public class AssignRoleUseCase {
    private final UserRepository userRepository;
    private final RoleRepository roleRepository;
    private final UserLock userLock;
    private final RefreshTokenRepository refreshTokens;
    private final AccessTokenRevocationStore accessTokens;
    private final SessionRevocationOutbox sessionRevocations;
    private AuthAuditSupport authAudit;
    private AuthMetrics authMetrics;

    @Autowired
    void setAuthAudit(AuthAuditSupport authAudit) { this.authAudit = authAudit; }

    @Autowired
    void setAuthMetrics(AuthMetrics authMetrics) { this.authMetrics = authMetrics; }

    @Transactional
    public User execute(AssignRoleCommand command) {
        var activeAdminIds = userRepository.lockActiveAdminUserIds();
        // Lock before the first read; a copy read earlier stays cached and could overwrite a concurrent deletion.
        userLock.lock(command.userId());
        User user = userRepository.findById(command.userId())
                .orElseThrow(() -> new UserNotFoundException("Không tìm thấy người dùng: " + command.userId()));
        if (command.roles() == null || command.roles().isEmpty()) {
            throw new RoleNotFoundException("Cần chọn ít nhất một vai trò");
        }
        boolean actorIsRoot = userRepository.findById(command.actorId()).map(User::isRootAdmin).orElse(false);
        AdminManagementPolicy.requireCanChangeRoles(actorIsRoot, user);
        Set<String> names = command.roles().stream()
                .map(role -> RoleName.from(role).name())
                .collect(Collectors.toSet());
        Set<RoleName> roleNames = names.stream().map(RoleName::valueOf).collect(Collectors.toSet());
        RoleAssignmentPolicy.validate(roleNames);
        // Removing one's own ADMIN cannot happen here: only the root changes roles, and nobody changes the root's.
        boolean activeAdmin = user.getStatus() == UserStatus.ACTIVE && user.isAdmin();
        if (activeAdmin && !roleNames.contains(RoleName.ADMIN) && activeAdminIds.size() <= 1) {
            throw new UserManagementRuleViolationException("LAST_ADMIN",
                    "Không thể gỡ vai trò của quản trị viên đang hoạt động cuối cùng.");
        }
        Set<Role> roles = new HashSet<>(roleRepository.findByNames(names));
        if (roles.size() != names.size()) {
            throw new RoleNotFoundException("Một hoặc nhiều vai trò không tồn tại");
        }
        String previousRole = user.getRoles().stream().map(role -> role.getName().name()).sorted().findFirst().orElse(null);
        user.assignRoles(roles);
        User saved = userRepository.save(user);
        refreshTokens.revokeAllActiveForUser(user.getId(), LocalDateTime.now(), "ADMIN");
        accessTokens.revokeUser(user.getId(), Instant.now());
        sessionRevocations.allSessions(user.getId(), SessionRevocationOutbox.ADMIN);
        if (authAudit != null) authAudit.record("ROLE_CHANGED", user.getId(), null,
                roleChangeDetail(command.actorId(), previousRole, roleNames.iterator().next().name()));
        if (authMetrics != null) authMetrics.record("auth.session.revoked", "reason", "ADMIN");
        return saved;
    }

    private static java.util.Map<String, Object> roleChangeDetail(java.util.UUID actorId, String previousRole, String role) {
        var detail = new java.util.HashMap<String, Object>();
        detail.put("reason", "ADMIN");
        detail.put("actorId", actorId);
        detail.put("role", role);
        if (previousRole != null) detail.put("previousRole", previousRole);
        return detail;
    }
}
