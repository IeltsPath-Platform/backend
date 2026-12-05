package com.ieltspath.user.domain.service;

import com.ieltspath.user.domain.exception.UserManagementRuleViolationException;
import com.ieltspath.user.domain.vo.RoleName;
import org.junit.jupiter.api.Test;

import java.util.EnumSet;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class RoleAssignmentPolicyTest {
    @Test
    void allowsEachRoleOnItsOwn() {
        for (RoleName role : RoleName.values()) {
            assertThatCode(() -> RoleAssignmentPolicy.validate(Set.of(role))).doesNotThrowAnyException();
        }
    }

    @Test
    void rejectsEveryPairOfRoles() {
        for (RoleName first : RoleName.values()) {
            for (RoleName second : RoleName.values()) {
                if (first == second) {
                    continue;
                }
                assertThatThrownBy(() -> RoleAssignmentPolicy.validate(EnumSet.of(first, second)))
                        .as(first + " + " + second)
                        .isInstanceOf(UserManagementRuleViolationException.class)
                        .hasMessageContaining("exactly one role")
                        .extracting(exception -> ((UserManagementRuleViolationException) exception).getCode())
                        .isEqualTo("ROLE_CONFLICT");
            }
        }
    }

    @Test
    void rejectsNoRoleAtAll() {
        assertThatThrownBy(() -> RoleAssignmentPolicy.validate(Set.of()))
                .isInstanceOf(UserManagementRuleViolationException.class)
                .extracting(exception -> ((UserManagementRuleViolationException) exception).getCode())
                .isEqualTo("ROLE_CONFLICT");
    }
}