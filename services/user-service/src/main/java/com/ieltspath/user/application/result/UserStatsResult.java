package com.ieltspath.user.application.result;

import com.ieltspath.user.domain.vo.RoleName;
import com.ieltspath.user.domain.vo.UserStatus;

import java.util.Map;

/** Account counts for the system overview. Self-deleted accounts are not counted. */
public record UserStatsResult(long total, Map<UserStatus, Long> byStatus, Map<RoleName, Long> byRole) {
}
