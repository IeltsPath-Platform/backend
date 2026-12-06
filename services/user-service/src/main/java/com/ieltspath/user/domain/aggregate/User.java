package com.ieltspath.user.domain.aggregate;

import com.ieltspath.user.domain.exception.UserManagementRuleViolationException;
import com.ieltspath.user.domain.vo.Email;
import com.ieltspath.user.domain.vo.FullName;
import com.ieltspath.user.domain.vo.PhoneNumber;
import com.ieltspath.user.domain.vo.RoleName;
import com.ieltspath.user.domain.vo.UserStatus;
import lombok.AccessLevel;
import lombok.Getter;

import java.time.LocalDateTime;
import java.util.Collections;
import java.util.HashSet;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

/**
 * A user account. A new account is made with {@link #register} or {@link #registerWithGoogle}, which give it the state
 * the rules allow; {@link #restore} rebuilds one that was stored, as the persistence mapper does.
 */
@Getter
public class User {
    private UUID id;
    private Email email;
    private String passwordHash;
    private String fullName;
    private PhoneNumber phoneNumber;
    private UserStatus status;
    @Getter(AccessLevel.NONE)
    private Set<Role> roles = new HashSet<>();
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
    private LocalDateTime emailVerifiedAt;
    private LocalDateTime passwordClearedAt;
    private LocalDateTime deletedAt;
    /** The one administrator allowed to change roles and to manage other administrators; set only in the database. */
    private boolean rootAdmin;

    private User(UUID id, Email email, String passwordHash, String fullName, PhoneNumber phoneNumber, UserStatus status,
                 Set<Role> roles, LocalDateTime createdAt, LocalDateTime updatedAt, LocalDateTime emailVerifiedAt,
                 LocalDateTime passwordClearedAt, LocalDateTime deletedAt, boolean rootAdmin) {
        this.id = id;
        this.email = email;
        this.passwordHash = passwordHash;
        this.fullName = fullName;
        this.phoneNumber = phoneNumber;
        this.status = status;
        this.roles = roles == null ? new HashSet<>() : new HashSet<>(roles);
        this.createdAt = createdAt;
        this.updatedAt = updatedAt;
        this.emailVerifiedAt = emailVerifiedAt;
        this.passwordClearedAt = passwordClearedAt;
        this.deletedAt = deletedAt;
        this.rootAdmin = rootAdmin;
    }

    /** A new account created by an administrator or the sign-up form: active, with a password hash and its roles. */
    public static User register(Email email, String passwordHash, String fullName, PhoneNumber phoneNumber,
                                Set<Role> roles) {
        return new User(null, Objects.requireNonNull(email, "email"), Objects.requireNonNull(passwordHash, "passwordHash"),
                Objects.requireNonNull(fullName, "fullName"), phoneNumber, UserStatus.ACTIVE, roles, null, null, null,
                null, null, false);
    }

    /** A new account made by Google sign-in: active, no password, and an address Google has already proven. */
    public static User registerWithGoogle(Email email, String fullName, Set<Role> roles, LocalDateTime verifiedAt) {
        return new User(null, Objects.requireNonNull(email, "email"), null, Objects.requireNonNull(fullName, "fullName"),
                PhoneNumber.parse(null), UserStatus.ACTIVE, roles, null, null,
                Objects.requireNonNull(verifiedAt, "verifiedAt"), null, null, false);
    }

    /** Rebuilds an account from what was stored; it checks nothing, since stored state was valid when it was written. */
    public static User restore(UUID id, Email email, String passwordHash, String fullName, PhoneNumber phoneNumber,
                               UserStatus status, Set<Role> roles, LocalDateTime createdAt, LocalDateTime updatedAt,
                               LocalDateTime emailVerifiedAt, LocalDateTime passwordClearedAt, LocalDateTime deletedAt,
                               boolean rootAdmin) {
        return new User(id, email, passwordHash, fullName, phoneNumber, status, roles, createdAt, updatedAt,
                emailVerifiedAt, passwordClearedAt, deletedAt, rootAdmin);
    }

    public void updateProfile(String fullName, PhoneNumber phoneNumber) {
        requireNotDeleted();
        this.fullName = new FullName(fullName).value();
        this.phoneNumber = phoneNumber;
        touch();
    }

    public void assignRoles(Set<Role> roles) {
        requireNotDeleted();
        this.roles = roles == null ? new HashSet<>() : new HashSet<>(roles);
        touch();
    }

    public void changeStatus(UserStatus status) {
        if (status == null) {
            throw new IllegalArgumentException("Trạng thái người dùng không được để trống");
        }
        requireNotDeleted();
        if (status == UserStatus.DELETED) {
            throw new UserManagementRuleViolationException("DELETED_STATUS_RESERVED",
                    "Không thể đặt trạng thái Đã xóa ở đây. Tài khoản chỉ bị xóa qua chức năng xóa tài khoản.");
        }
        this.status = status;
        touch();
    }

    public void deactivate() {
        requireNotDeleted();
        this.status = UserStatus.INACTIVE;
        touch();
    }

    /** A deleted account keeps its row only as an anonymous tombstone, so nothing may bring it back or refill it. */
    public void requireNotDeleted() {
        if (this.status == UserStatus.DELETED) {
            throw new UserManagementRuleViolationException("ACCOUNT_DELETED",
                    "Tài khoản này đã bị xóa nên không thể thay đổi.");
        }
    }

    public void markDeleted(LocalDateTime now) {
        this.status = UserStatus.DELETED;
        this.deletedAt = now;
        this.email = new Email("deleted+" + this.id + "@deleted.local");
        this.fullName = "Người dùng đã xóa";
        this.phoneNumber = null;
        this.passwordHash = null;
        this.passwordClearedAt = null;
        this.emailVerifiedAt = null;
        touch();
    }

    public void changePassword(String newPasswordHash) {
        if (newPasswordHash == null || newPasswordHash.isBlank()) {
            throw new IllegalArgumentException("Mật khẩu băm không được để trống");
        }
        this.passwordHash = newPasswordHash;
        this.passwordClearedAt = null;
        touch();
    }

    /** Removes the password and remembers that it once existed, unlike an account that was created without one. */
    public void clearPassword() {
        this.passwordHash = null;
        this.passwordClearedAt = LocalDateTime.now();
        touch();
    }

    /**
     * True for an account that has no password and never had one, such as one created by Google sign-in. An account whose
     * password was removed (see {@link #clearPassword()}) is not, so it can still choose a new password.
     */
    public boolean hasNeverHadPassword() {
        return (passwordHash == null || passwordHash.isBlank()) && passwordClearedAt == null;
    }

    /** Marks the address as proven by the owner (verification link, completed reset, or Google sign-up). Idempotent. */
    public void markEmailVerified(LocalDateTime at) {
        if (emailVerifiedAt == null) {
            this.emailVerifiedAt = at;
            touch();
        }
    }

    public boolean isEmailVerified() {
        return emailVerifiedAt != null;
    }

    public boolean isAdmin() {
        return roles.stream().anyMatch(role -> role.getName() == RoleName.ADMIN);
    }

    public Set<Role> getRoles() {
        return Collections.unmodifiableSet(new HashSet<>(roles));
    }

    private void touch() {
        this.updatedAt = LocalDateTime.now();
    }
}
