package com.ieltspath.user.application.usecase;

import com.ieltspath.user.domain.vo.LockReason;
import com.ieltspath.user.support.UserFixtures;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import com.ieltspath.user.domain.exception.InvalidUserStatusException;
import com.ieltspath.user.application.command.ChangeUserStatusCommand;
import com.ieltspath.user.application.port.UserLock;
import com.ieltspath.user.application.port.AccessTokenRevocationStore;
import com.ieltspath.user.domain.aggregate.User;
import com.ieltspath.user.domain.repository.UserRepository;
import com.ieltspath.user.domain.repository.RefreshTokenRepository;
import com.ieltspath.user.domain.vo.Email;
import com.ieltspath.user.domain.vo.UserStatus;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Optional;
import java.util.UUID;
import java.time.LocalDateTime;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ChangeUserStatusUseCaseTest {
    @Mock
    private UserRepository userRepository;
    @Mock
    private UserLock userLock;
    @Mock
    private RefreshTokenRepository refreshTokens;
    @Mock
    private AccessTokenRevocationStore accessTokens;
    @Mock
    private SessionRevocationOutbox sessionRevocations;
    @Mock
    private AuthAuditSupport authAudit;
    @InjectMocks
    private ChangeUserStatusUseCase useCase;

    @Test
    void changesUserStatus() {
        UUID userId = UUID.randomUUID();
        User user = UserFixtures.user()
                .id(userId)
                .email(new Email("user@example.com"))
                .fullName("User One")
                .status(UserStatus.ACTIVE)
                .build();
        when(userRepository.lockActiveAdminUserIds()).thenReturn(java.util.List.of());
        when(userRepository.findById(userId)).thenReturn(Optional.of(user));
        when(userRepository.save(any(User.class))).thenAnswer(invocation -> invocation.getArgument(0));

        useCase.setAuthAudit(authAudit);
        UUID actorId = UUID.randomUUID();

        User updated = useCase.execute(new ChangeUserStatusCommand(userId, UserStatus.LOCKED, LockReason.SPAM, actorId));

        verify(authAudit).record("ACCOUNT_STATUS_CHANGED", userId, null,
                java.util.Map.of("reason", "LOCKED", "lockReason", "SPAM", "actorId", actorId));

        assertThat(updated.getStatus()).isEqualTo(UserStatus.LOCKED);
        verify(refreshTokens).revokeAllActiveForUser(eq(userId), any(LocalDateTime.class), eq("ADMIN"));
        verify(sessionRevocations).allSessions(userId, SessionRevocationOutbox.ADMIN);
    }

    @Test
    void rejectsAMissingStatusBeforeAnyLookup() {
        assertThatThrownBy(() -> useCase.execute(new ChangeUserStatusCommand(UUID.randomUUID(), null, null, UUID.randomUUID())))
                .isInstanceOf(InvalidUserStatusException.class)
                .hasMessage("Trạng thái người dùng không được để trống");
        verifyNoInteractions(userRepository);
    }
}
