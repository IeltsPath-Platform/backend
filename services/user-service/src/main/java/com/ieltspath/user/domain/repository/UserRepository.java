package com.ieltspath.user.domain.repository;

import com.ieltspath.user.domain.aggregate.User;
import com.ieltspath.user.domain.result.UserPage;
import com.ieltspath.user.domain.vo.RoleName;
import com.ieltspath.user.domain.vo.UserStatus;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

public interface UserRepository {
    User save(User user);
    void clearPasswordHash(UUID userId);
    int updatePasswordHashIfUnchanged(UUID userId, String oldHash, String newHash);
    Optional<User> findById(UUID id);
    Optional<User> findByEmail(String email);
    boolean existsByEmail(String email);
    boolean existsByPhoneNumber(String phoneNumber);
    boolean existsByPhoneNumberAndIdNot(String phoneNumber, UUID id);
    List<UUID> lockActiveAdminUserIds();
    List<User> findAll();
    /** Accounts per status, without self-deleted ones. A status with no account is left out. */
    Map<UserStatus, Long> countByStatus();
    /** Accounts per role, without self-deleted ones. A role with no account is left out. */
    Map<RoleName, Long> countByRole();
    /** {@code excludedId}, when given, is left out of both the rows and the total. */
    UserPage findPage(RoleName role, UserStatus status, String search, UUID excludedId, int page, int size);
    /** Up to {@code limit} users whose id sorts after {@code lastId}, in id order, for walking all accounts in batches. */
    List<User> findAfterId(UUID lastId, int limit);
}
