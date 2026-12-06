package com.ieltspath.user.domain.service;

import com.ieltspath.user.domain.exception.UserManagementRuleViolationException;
import com.ieltspath.user.domain.vo.RoleName;

import java.util.Set;
import java.util.stream.Collectors;

/**
 * An account holds exactly one role. Every area of the product (learner, content, grading, sales, administration) belongs
 * to one role, so an account never gets the combined permissions of two of them.
 */
public final class RoleAssignmentPolicy {
    private RoleAssignmentPolicy() {
    }

    public static void validate(Set<RoleName> roles) {
        if (roles == null || roles.size() != 1) {
            String given = roles == null ? "[]" : roles.stream().map(RoleName::name).sorted().collect(Collectors.joining(", ", "[", "]"));
            throw new UserManagementRuleViolationException(
                    "ROLE_CONFLICT",
                    "Mỗi tài khoản chỉ được giữ đúng một vai trò, nhưng nhận được " + given + "."
            );
        }
    }
}