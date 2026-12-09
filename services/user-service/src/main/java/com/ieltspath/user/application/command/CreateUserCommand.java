package com.ieltspath.user.application.command;

import java.util.Set;
import java.util.UUID;

/** {@code actorId} is the administrator creating the account, or null for public sign-up. */
public record CreateUserCommand(String email, String password, String fullName, String phoneNumber, Set<String> roles,
                                UUID actorId) {
}
