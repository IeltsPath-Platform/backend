package com.ieltspath.user.domain.service;

import com.ieltspath.user.domain.aggregate.User;
import com.ieltspath.user.domain.exception.UserManagementRuleViolationException;
import com.ieltspath.user.domain.vo.RoleName;

import java.util.Set;

/**
 * Who may act on which account in user management. Only the root administrator changes roles (granting ADMIN
 * included) and manages other administrators; ordinary administrators manage non-administrator accounts only, so two
 * of them cannot strip each other's access. Nobody changes the root administrator's account here.
 *
 * <p>Rules about acting on one's own account (no self-lock, no self-reset) stay in the use cases and run first.
 */
public final class AdminManagementPolicy {
    public static final String ROLE_CHANGE_ROOT_ONLY = "ROLE_CHANGE_ROOT_ONLY";
    public static final String ADMIN_GRANT_ROOT_ONLY = "ADMIN_GRANT_ROOT_ONLY";
    public static final String PEER_ADMIN_PROTECTED = "PEER_ADMIN_PROTECTED";
    public static final String ROOT_ADMIN_PROTECTED = "ROOT_ADMIN_PROTECTED";

    private AdminManagementPolicy() {
    }

    /** Changing the roles of an existing account. */
    public static void requireCanChangeRoles(boolean actorIsRoot, User target) {
        requireNotRoot(target);
        if (!actorIsRoot) {
            throw new UserManagementRuleViolationException(ROLE_CHANGE_ROOT_ONLY,
                    "Chỉ quản trị viên gốc mới được phân quyền cho tài khoản.");
        }
    }

    /** Creating an account with these roles. */
    public static void requireCanCreateWithRoles(boolean actorIsRoot, Set<RoleName> roles) {
        if (roles.contains(RoleName.ADMIN) && !actorIsRoot) {
            throw new UserManagementRuleViolationException(ADMIN_GRANT_ROOT_ONLY,
                    "Chỉ quản trị viên gốc mới được tạo tài khoản Quản trị viên.");
        }
    }

    /** Locking, unlocking, deactivating or resetting the password of another account. */
    public static void requireCanManageAccount(boolean actorIsRoot, User target) {
        requireNotRoot(target);
        if (target.isAdmin() && !actorIsRoot) {
            throw new UserManagementRuleViolationException(PEER_ADMIN_PROTECTED,
                    "Bạn không thể thay đổi tài khoản của quản trị viên khác. Hãy nhờ quản trị viên gốc thực hiện.");
        }
    }

    private static void requireNotRoot(User target) {
        if (target.isRootAdmin()) {
            throw new UserManagementRuleViolationException(ROOT_ADMIN_PROTECTED,
                    "Tài khoản quản trị viên gốc được bảo vệ, không thể thay đổi ở đây.");
        }
    }
}
