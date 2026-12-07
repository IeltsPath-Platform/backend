package com.ieltspath.user.application.usecase;

import com.ieltspath.user.domain.vo.LockReason;
import com.ieltspath.user.support.UserFixtures;
import com.ieltspath.user.application.command.AssignRoleCommand;
import com.ieltspath.user.application.command.ChangeUserStatusCommand;
import com.ieltspath.user.application.command.CreateUserCommand;
import com.ieltspath.user.domain.aggregate.Role;
import com.ieltspath.user.domain.aggregate.User;
import com.ieltspath.user.domain.exception.InvalidUserStatusException;
import com.ieltspath.user.domain.exception.UserManagementRuleViolationException;
import com.ieltspath.user.domain.repository.RoleRepository;
import com.ieltspath.user.application.port.UserLock;
import com.ieltspath.user.application.port.AccessTokenRevocationStore;
import com.ieltspath.user.domain.repository.UserRepository;
import com.ieltspath.user.domain.repository.RefreshTokenRepository;
import com.ieltspath.user.domain.vo.Email;
import com.ieltspath.user.domain.vo.RoleName;
import com.ieltspath.user.domain.vo.UserStatus;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class UserManagementRulesUseCaseTest {
    @Mock UserRepository users;
    @Mock RoleRepository roles;
    @Mock PasswordEncoder passwordEncoder;
    @Mock UserLock userLock;
    @Mock AccessTokenRevocationStore accessTokens;
    @Mock RefreshTokenRepository refreshTokens;
    @Mock SessionRevocationOutbox sessionRevocations;

    private AssignRoleUseCase assignRole;
    private ChangeUserStatusUseCase changeStatus;
    private CreateUserUseCase createUser;

    @BeforeEach
    void setUp() {
        assignRole = new AssignRoleUseCase(users, roles, userLock, refreshTokens, accessTokens, sessionRevocations);
        changeStatus = new ChangeUserStatusUseCase(users, userLock, refreshTokens, accessTokens, sessionRevocations);
        createUser = new CreateUserUseCase(users, roles, passwordEncoder, new PasswordPolicyService(password -> false,
                new com.ieltspath.user.config.AuthPasswordProperties(8, 12)));
    }

    @Test
    void rejectsConflictingRolesOnCreate() {
        when(users.existsByEmail("admin@example.com")).thenReturn(false);
        when(users.existsByPhoneNumber("0123456789")).thenReturn(false);

        assertRule("ROLE_CONFLICT", () -> createUser.execute(new CreateUserCommand(
                "admin@example.com", "secret123", "Admin", "0123456789", Set.of("ADMIN", "CONTENT_AUTHOR"), null)));

        verify(roles, never()).findByNames(any());
        verify(users, never()).save(any());
    }

    @Test
    void onlyTheRootCreatesAnAdministratorAccount() {
        UUID actorId = UUID.randomUUID();
        when(users.existsByEmail("admin@example.com")).thenReturn(false);
        when(users.existsByPhoneNumber("0123456789")).thenReturn(false);
        when(users.findById(actorId)).thenReturn(Optional.of(user(actorId, UserStatus.ACTIVE, Set.of(RoleName.ADMIN))));

        assertRule("ADMIN_GRANT_ROOT_ONLY", () -> createUser.execute(new CreateUserCommand(
                "admin@example.com", "secret123", "Admin", "0123456789", Set.of("ADMIN"), actorId)));

        verify(users, never()).save(any());
    }

    @Test
    void rejectsConflictingRolesOnAssignment() {
        UUID target = UUID.randomUUID();
        UUID rootId = rootActor();
        when(users.lockActiveAdminUserIds()).thenReturn(List.of());
        when(users.findById(target)).thenReturn(Optional.of(user(target, UserStatus.ACTIVE, Set.of())));

        assertRule("ROLE_CONFLICT", () -> assignRole.execute(
                new AssignRoleCommand(target, Set.of("ADMIN", "EXAMINER"), rootId)));

        verify(users, never()).save(any());
    }

    @Test
    void anOrdinaryAdministratorChangesNobodysRoles() {
        UUID actorId = UUID.randomUUID();
        UUID target = UUID.randomUUID();
        when(users.lockActiveAdminUserIds()).thenReturn(List.of(actorId));
        when(users.findById(actorId)).thenReturn(Optional.of(user(actorId, UserStatus.ACTIVE, Set.of(RoleName.ADMIN))));
        when(users.findById(target)).thenReturn(Optional.of(user(target, UserStatus.ACTIVE, Set.of(RoleName.CUSTOMER))));

        assertRule("ROLE_CHANGE_ROOT_ONLY", () -> assignRole.execute(
                new AssignRoleCommand(target, Set.of("SALES_STAFF"), actorId)));
        // Its own roles included.
        assertRule("ROLE_CHANGE_ROOT_ONLY", () -> assignRole.execute(
                new AssignRoleCommand(actorId, Set.of("CUSTOMER"), actorId)));

        verify(users, never()).save(any());
    }

    @Test
    void twoOrdinaryAdministratorsCannotStripEachOther() {
        UUID first = UUID.randomUUID();
        UUID second = UUID.randomUUID();
        when(users.lockActiveAdminUserIds()).thenReturn(List.of(first, second));
        when(users.findById(first)).thenReturn(Optional.of(user(first, UserStatus.ACTIVE, Set.of(RoleName.ADMIN))));
        when(users.findById(second)).thenReturn(Optional.of(user(second, UserStatus.ACTIVE, Set.of(RoleName.ADMIN))));

        assertRule("ROLE_CHANGE_ROOT_ONLY", () -> assignRole.execute(new AssignRoleCommand(second, Set.of("CUSTOMER"), first)));
        assertRule("ROLE_CHANGE_ROOT_ONLY", () -> assignRole.execute(new AssignRoleCommand(first, Set.of("CUSTOMER"), second)));
        assertRule("PEER_ADMIN_PROTECTED", () -> changeStatus.execute(new ChangeUserStatusCommand(second, UserStatus.LOCKED, LockReason.SPAM, first)));

        verify(users, never()).save(any());
    }

    @Test
    void theRootAccountIsProtectedEvenFromItself() {
        UUID rootId = UUID.randomUUID();
        UUID otherAdmin = UUID.randomUUID();
        User root = UserFixtures.user().id(rootId).email(new Email("root@example.com")).fullName("Root")
                .status(UserStatus.ACTIVE).roles(roleSet(RoleName.ADMIN)).rootAdmin(true).build();
        when(users.lockActiveAdminUserIds()).thenReturn(List.of(rootId, otherAdmin));
        when(users.findById(rootId)).thenReturn(Optional.of(root));
        when(users.findById(otherAdmin)).thenReturn(Optional.of(user(otherAdmin, UserStatus.ACTIVE, Set.of(RoleName.ADMIN))));

        assertRule("ROOT_ADMIN_PROTECTED", () -> assignRole.execute(new AssignRoleCommand(rootId, Set.of("CUSTOMER"), otherAdmin)));
        assertRule("ROOT_ADMIN_PROTECTED", () -> assignRole.execute(new AssignRoleCommand(rootId, Set.of("ADMIN"), rootId)));
        assertRule("ROOT_ADMIN_PROTECTED", () -> changeStatus.execute(new ChangeUserStatusCommand(rootId, UserStatus.LOCKED, LockReason.SPAM, otherAdmin)));

        verify(users, never()).save(any());
    }

    @Test
    void theRootRemovesAnotherAdministrator() {
        UUID rootId = rootActor();
        UUID adminId = UUID.randomUUID();
        User admin = user(adminId, UserStatus.ACTIVE, Set.of(RoleName.ADMIN));
        Role customer = Role.builder().id(UUID.randomUUID()).name(RoleName.CUSTOMER).build();
        when(users.lockActiveAdminUserIds()).thenReturn(List.of(rootId, adminId));
        when(users.findById(adminId)).thenReturn(Optional.of(admin));
        when(roles.findByNames(Set.of("CUSTOMER"))).thenReturn(List.of(customer));
        when(users.save(any(User.class))).thenAnswer(invocation -> invocation.getArgument(0));

        User saved = assignRole.execute(new AssignRoleCommand(adminId, Set.of("CUSTOMER"), rootId));

        org.assertj.core.api.Assertions.assertThat(saved.isAdmin()).isFalse();
        verify(sessionRevocations).allSessions(adminId, SessionRevocationOutbox.ADMIN);
    }

    @Test
    void anOrdinaryAdministratorStillManagesNonAdministrators() {
        UUID actorId = UUID.randomUUID();
        UUID learner = UUID.randomUUID();
        User target = user(learner, UserStatus.ACTIVE, Set.of(RoleName.CUSTOMER));
        when(users.lockActiveAdminUserIds()).thenReturn(List.of(actorId));
        when(users.findById(actorId)).thenReturn(Optional.of(user(actorId, UserStatus.ACTIVE, Set.of(RoleName.ADMIN))));
        when(users.findById(learner)).thenReturn(Optional.of(target));
        when(users.save(any(User.class))).thenAnswer(invocation -> invocation.getArgument(0));

        changeStatus.execute(new ChangeUserStatusCommand(learner, UserStatus.LOCKED, LockReason.SPAM, actorId));

        verify(users).save(target);
    }

    @Test
    void rejectsRemovingAdminFromLastActiveAdministrator() {
        UUID adminId = UUID.randomUUID();
        UUID rootId = rootActor();
        when(users.lockActiveAdminUserIds()).thenReturn(List.of(adminId));
        when(users.findById(adminId)).thenReturn(Optional.of(user(adminId, UserStatus.ACTIVE, Set.of(RoleName.ADMIN))));

        assertRule("LAST_ADMIN", () -> assignRole.execute(
                new AssignRoleCommand(adminId, Set.of("CUSTOMER"), rootId)));

        verify(users, never()).save(any());
    }

    @Test
    void rejectsChangingOwnStatusAwayFromActive() {
        UUID adminId = UUID.randomUUID();
        when(users.lockActiveAdminUserIds()).thenReturn(List.of(adminId));
        when(users.findById(adminId)).thenReturn(Optional.of(user(adminId, UserStatus.ACTIVE, Set.of(RoleName.ADMIN))));

        assertRule("SELF_ACCOUNT_CHANGE", () -> changeStatus.execute(
                new ChangeUserStatusCommand(adminId, UserStatus.LOCKED, LockReason.SPAM, adminId)));

        verify(users, never()).save(any());
    }

    @Test
    void rejectsLockingLastActiveAdministrator() {
        UUID adminId = UUID.randomUUID();
        UUID rootId = rootActor();
        when(users.lockActiveAdminUserIds()).thenReturn(List.of(adminId));
        when(users.findById(adminId)).thenReturn(Optional.of(user(adminId, UserStatus.ACTIVE, Set.of(RoleName.ADMIN))));

        assertRule("LAST_ADMIN", () -> changeStatus.execute(
                new ChangeUserStatusCommand(adminId, UserStatus.LOCKED, LockReason.SPAM, rootId)));

        verify(users, never()).save(any());
    }

    @Test
    void anAdministratorOnlyLocksAndUnlocks() {
        for (UserStatus status : List.of(UserStatus.INACTIVE, UserStatus.PENDING_VERIFY, UserStatus.DELETED)) {
            assertThatThrownBy(() -> changeStatus.execute(
                    new ChangeUserStatusCommand(UUID.randomUUID(), status, null, UUID.randomUUID())))
                    .isInstanceOf(InvalidUserStatusException.class)
                    .hasMessageContaining("chỉ được khóa hoặc mở khóa");
        }
        verify(users, never()).save(any());
    }

    @Test
    void lockingNeedsAReason() {
        assertThatThrownBy(() -> changeStatus.execute(
                new ChangeUserStatusCommand(UUID.randomUUID(), UserStatus.LOCKED, null, UUID.randomUUID())))
                .isInstanceOf(InvalidUserStatusException.class)
                .hasMessageContaining("lý do khóa");
        verify(users, never()).save(any());
    }

    @Test
    void creatingFromTheAdministratorScreenNeedsAStaffRole() {
        assertRule("STAFF_ROLE_REQUIRED", () -> createUser.execute(new CreateUserCommand(
                "new@example.com", "secret123", "New User", null, Set.of("CUSTOMER"), UUID.randomUUID())));
        assertRule("STAFF_ROLE_REQUIRED", () -> createUser.execute(new CreateUserCommand(
                "new@example.com", "secret123", "New User", null, null, UUID.randomUUID())));
        verify(users, never()).save(any());
    }

    /** A root administrator the repository returns; its id is the actor of the call. */
    private UUID rootActor() {
        UUID rootId = UUID.randomUUID();
        when(users.findById(rootId)).thenReturn(Optional.of(UserFixtures.user().id(rootId)
                .email(new Email("root@example.com")).fullName("Root").status(UserStatus.ACTIVE)
                .roles(roleSet(RoleName.ADMIN)).rootAdmin(true).build()));
        return rootId;
    }

    private Set<Role> roleSet(RoleName... names) {
        return java.util.Arrays.stream(names)
                .map(name -> Role.builder().id(UUID.randomUUID()).name(name).build())
                .collect(java.util.stream.Collectors.toSet());
    }

    private User user(UUID id, UserStatus status, Set<RoleName> roleNames) {
        return UserFixtures.user().id(id).email(new Email(id + "@example.com")).fullName("Test User")
                .status(status).roles(roleSet(roleNames.toArray(RoleName[]::new))).build();
    }

    private void assertRule(String code, org.assertj.core.api.ThrowableAssert.ThrowingCallable operation) {
        assertThatThrownBy(operation)
                .isInstanceOf(UserManagementRuleViolationException.class)
                .extracting(exception -> ((UserManagementRuleViolationException) exception).getCode())
                .isEqualTo(code);
    }
}
