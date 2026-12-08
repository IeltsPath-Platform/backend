package com.ieltspath.user.infrastructure.persistence.repository;

import com.ieltspath.user.infrastructure.persistence.entity.UserJpaEntity;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface UserJpaRepository extends JpaRepository<UserJpaEntity, UUID> {
    @EntityGraph(attributePaths = "roles")
    Optional<UserJpaEntity> findWithRolesById(UUID id);

    @EntityGraph(attributePaths = "roles")
    @Query("select user from UserJpaEntity user where lower(user.email) = lower(:email)")
    Optional<UserJpaEntity> findByEmail(@Param("email") String email);

    @EntityGraph(attributePaths = "roles")
    List<UserJpaEntity> findAll();

    @EntityGraph(attributePaths = "roles")
    List<UserJpaEntity> findAllWithRolesByIdIn(Collection<UUID> ids);

    @Query(value = """
            SELECT u.id FROM users u
            WHERE (CAST(:status AS varchar) IS NULL OR u.status = :status)
              AND (CAST(:role AS varchar) IS NULL OR EXISTS (
                  SELECT 1 FROM user_roles ur JOIN roles r ON r.id = ur.role_id
                  WHERE ur.user_id = u.id AND r.name = :role))
              AND (CAST(:search AS varchar) IS NULL OR position(:search in lower(u.email)) > 0
                  OR position(:search in lower(u.full_name)) > 0)
              AND (CAST(:excludedId AS varchar) IS NULL OR u.id <> CAST(CAST(:excludedId AS varchar) AS uuid))
            ORDER BY u.created_at ASC, u.id ASC
            """,
            countQuery = """
            SELECT count(*) FROM users u
            WHERE (CAST(:status AS varchar) IS NULL OR u.status = :status)
              AND (CAST(:role AS varchar) IS NULL OR EXISTS (
                  SELECT 1 FROM user_roles ur JOIN roles r ON r.id = ur.role_id
                  WHERE ur.user_id = u.id AND r.name = :role))
              AND (CAST(:search AS varchar) IS NULL OR position(:search in lower(u.email)) > 0
                  OR position(:search in lower(u.full_name)) > 0)
              AND (CAST(:excludedId AS varchar) IS NULL OR u.id <> CAST(CAST(:excludedId AS varchar) AS uuid))
            """, nativeQuery = true)
    Page<UUID> findPageIds(@Param("role") String role, @Param("status") String status,
                           @Param("search") String search, @Param("excludedId") String excludedId, Pageable pageable);

    @Query(value = "SELECT u.status, count(*) FROM users u WHERE u.status <> 'DELETED' GROUP BY u.status", nativeQuery = true)
    List<Object[]> countGroupedByStatus();

    @Query(value = """
            SELECT r.name, count(*) FROM user_roles ur
            JOIN roles r ON r.id = ur.role_id
            JOIN users u ON u.id = ur.user_id
            WHERE u.status <> 'DELETED'
            GROUP BY r.name
            """, nativeQuery = true)
    List<Object[]> countGroupedByRole();

    // No entity graph: fetching the roles collection together with a page limit would page in memory.
    List<UserJpaEntity> findByIdGreaterThanOrderByIdAsc(UUID id, org.springframework.data.domain.Pageable pageable);

    @Query("select count(user) > 0 from UserJpaEntity user where lower(user.email) = lower(:email)")
    boolean existsByEmail(@Param("email") String email);
    boolean existsByPhoneNumber(String phoneNumber);
    boolean existsByPhoneNumberAndIdNot(String phoneNumber, UUID id);

    @Modifying
    @Query("update UserJpaEntity user set user.passwordHash = null, user.passwordClearedAt = current_timestamp "
            + "where user.id = :userId")
    int clearPasswordHash(@Param("userId") UUID userId);

    @Modifying
    @Query("update UserJpaEntity user set user.passwordHash = :newHash where user.id = :userId and user.passwordHash = :oldHash")
    int updatePasswordHashIfUnchanged(@Param("userId") UUID userId, @Param("oldHash") String oldHash,
                                      @Param("newHash") String newHash);

    @Query(value = """
            SELECT u.id
            FROM users u
            JOIN user_roles ur ON ur.user_id = u.id
            JOIN roles r ON r.id = ur.role_id
            WHERE u.status = 'ACTIVE' AND r.name = 'ADMIN'
            ORDER BY u.id
            FOR UPDATE OF u
            """, nativeQuery = true)
    List<UUID> lockActiveAdminUserIds();
}
