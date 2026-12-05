package com.ieltspath.user.support;

import com.ieltspath.user.domain.aggregate.Role;
import com.ieltspath.user.domain.aggregate.User;
import com.ieltspath.user.domain.vo.Email;
import com.ieltspath.user.domain.vo.PhoneNumber;
import com.ieltspath.user.domain.vo.UserStatus;

import java.time.LocalDateTime;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

/** Builds users in any stored state for tests, through the same {@link User#restore} the persistence mapper uses. */
public final class UserFixtures {
    private UserFixtures() {}

    public static Builder user() {
        return new Builder();
    }

    public static final class Builder {
        private UUID id;
        private Email email;
        private String passwordHash;
        private String fullName;
        private PhoneNumber phoneNumber;
        private UserStatus status;
        private Set<Role> roles = new HashSet<>();
        private LocalDateTime createdAt;
        private LocalDateTime updatedAt;
        private LocalDateTime emailVerifiedAt;
        private LocalDateTime passwordClearedAt;
        private LocalDateTime deletedAt;
        private boolean rootAdmin;

        public Builder id(UUID id) { this.id = id; return this; }
        public Builder email(Email email) { this.email = email; return this; }
        public Builder passwordHash(String passwordHash) { this.passwordHash = passwordHash; return this; }
        public Builder fullName(String fullName) { this.fullName = fullName; return this; }
        public Builder phoneNumber(PhoneNumber phoneNumber) { this.phoneNumber = phoneNumber; return this; }
        public Builder status(UserStatus status) { this.status = status; return this; }
        public Builder roles(Set<Role> roles) { this.roles = roles; return this; }
        public Builder createdAt(LocalDateTime createdAt) { this.createdAt = createdAt; return this; }
        public Builder updatedAt(LocalDateTime updatedAt) { this.updatedAt = updatedAt; return this; }
        public Builder emailVerifiedAt(LocalDateTime emailVerifiedAt) { this.emailVerifiedAt = emailVerifiedAt; return this; }
        public Builder passwordClearedAt(LocalDateTime passwordClearedAt) { this.passwordClearedAt = passwordClearedAt; return this; }
        public Builder deletedAt(LocalDateTime deletedAt) { this.deletedAt = deletedAt; return this; }
        public Builder rootAdmin(boolean rootAdmin) { this.rootAdmin = rootAdmin; return this; }

        public User build() {
            return User.restore(id, email, passwordHash, fullName, phoneNumber, status, roles, createdAt, updatedAt,
                    emailVerifiedAt, passwordClearedAt, deletedAt, rootAdmin);
        }
    }
}
