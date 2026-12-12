package com.ieltspath.user.application.usecase;

import com.ieltspath.events.user.UserEmailVerificationStateV1;
import com.ieltspath.user.application.command.CreateUserCommand;
import com.ieltspath.user.domain.aggregate.Role;
import com.ieltspath.user.domain.aggregate.User;
import com.ieltspath.user.domain.exception.EmailAlreadyExistsException;
import com.ieltspath.user.domain.exception.PhoneAlreadyExistsException;
import com.ieltspath.user.domain.exception.RoleNotFoundException;
import com.ieltspath.user.domain.repository.RoleRepository;
import com.ieltspath.user.domain.repository.UserRepository;
import com.ieltspath.user.domain.service.AdminManagementPolicy;
import com.ieltspath.user.domain.service.RoleAssignmentPolicy;
import com.ieltspath.user.domain.vo.Email;
import com.ieltspath.user.domain.vo.FullName;
import com.ieltspath.user.domain.vo.PhoneNumber;
import com.ieltspath.user.domain.vo.RoleName;
import com.ieltspath.user.domain.vo.UserStatus;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.ieltspath.user.domain.exception.UserManagementRuleViolationException;
import java.time.Instant;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Slf4j
public class CreateUserUseCase {
    private final UserRepository userRepository;
    private final RoleRepository roleRepository;
    private final PasswordEncoder passwordEncoder;
    private final PasswordPolicyService passwordPolicy;

    private AuthAuditSupport authAudit;
    private UserNoticeOutbox notices;

    @Autowired
    void setAuthAudit(AuthAuditSupport authAudit) { this.authAudit = authAudit; }

    @Autowired(required = false)
    void setNotices(UserNoticeOutbox notices) { this.notices = notices; }

    /** Self registration passes no {@code actorId}; an administrator creating a staff account passes their own. */
    @Transactional
    public User execute(CreateUserCommand command) {
        log.info("Create local user requested roleCount={}", command.roles() == null ? 0 : command.roles().size());
        Email email = new Email(command.email());
        PhoneNumber phoneNumber = PhoneNumber.parse(command.phoneNumber());
        if (userRepository.existsByEmail(email.value())) {
            throw new EmailAlreadyExistsException("Email đã tồn tại: " + email.value());
        }
        if (phoneNumber.value() != null && userRepository.existsByPhoneNumber(phoneNumber.value())) {
            throw new PhoneAlreadyExistsException("Số điện thoại đã tồn tại: " + phoneNumber.value());
        }
        User user = User.register(email,
                passwordEncoder.encode(requirePassword(command.password(), email.value(), command.fullName(), phoneNumber.value())),
                new FullName(command.fullName()).value(), phoneNumber, resolveRoles(command.roles(), command.actorId()));
        User savedUser = userRepository.save(user);
        if (notices != null && savedUser.getEmail() != null) {
            UUID stateId = UUID.randomUUID();
            notices.enqueue(stateId, savedUser.getId(), UserEmailVerificationStateV1.EVENT_TYPE,
                    new UserEmailVerificationStateV1(stateId, UserEmailVerificationStateV1.EVENT_TYPE, Instant.now(),
                            savedUser.getId(), savedUser.isEmailVerified(), savedUser.getEmail().value(), savedUser.getFullName()));
        }
        if (authAudit != null && command.actorId() != null) {
            authAudit.record("ADMIN_USER_CREATED", savedUser.getId(), null, Map.of("actorId", command.actorId(),
                    "role", savedUser.getRoles().iterator().next().getName().name()));
        }
        log.info("Create local user completed userId={} status={}", savedUser.getId(), savedUser.getStatus());
        return savedUser;
    }

    private Set<Role> resolveRoles(Set<String> requestedRoles, UUID actorId) {
        Set<String> roleNames = requestedRoles == null || requestedRoles.isEmpty()
                ? Set.of(RoleName.CUSTOMER.name())
                : requestedRoles.stream().map(role -> RoleName.from(role).name()).collect(Collectors.toSet());
        Set<RoleName> names = roleNames.stream().map(RoleName::valueOf).collect(Collectors.toSet());
        RoleAssignmentPolicy.validate(names);
        // Learners register themselves; the administrator screen creates staff accounts only.
        if (actorId != null && names.contains(RoleName.CUSTOMER)) {
            throw new UserManagementRuleViolationException("STAFF_ROLE_REQUIRED",
                    "Học viên tự đăng ký tài khoản. Hãy chọn một vai trò nhân sự.");
        }
        if (names.contains(RoleName.ADMIN)) {
            boolean actorIsRoot = actorId != null && userRepository.findById(actorId).map(User::isRootAdmin).orElse(false);
            AdminManagementPolicy.requireCanCreateWithRoles(actorIsRoot, names);
        }
        Set<Role> roles = new HashSet<>(roleRepository.findByNames(roleNames));
        if (roles.size() != roleNames.size()) {
            throw new RoleNotFoundException("Một hoặc nhiều vai trò không tồn tại");
        }
        return roles;
    }

    private String requirePassword(String password, String email, String fullName, String phone) {
        if (password == null || password.isBlank()) {
            throw new IllegalArgumentException("Mật khẩu không được để trống");
        }
        passwordPolicy.check(password, email, fullName, phone);
        return password;
    }
}
