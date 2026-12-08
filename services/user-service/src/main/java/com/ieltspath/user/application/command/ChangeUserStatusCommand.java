package com.ieltspath.user.application.command;

import com.ieltspath.user.domain.vo.LockReason;
import com.ieltspath.user.domain.vo.UserStatus;

import java.util.UUID;

/** {@code lockReason} is required when locking and ignored when unlocking. */
public record ChangeUserStatusCommand(UUID userId, UserStatus status, LockReason lockReason, UUID actorId) {
}
