package com.ieltspath.user.application.usecase;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import com.ieltspath.user.domain.aggregate.RefreshToken;
import com.ieltspath.user.application.port.AccessTokenRevocationStore;
import com.ieltspath.user.domain.repository.RefreshTokenRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class LogoutUseCaseTest {
    @Mock
    private RefreshTokenRepository refreshTokenRepository;
    @Mock
    private TokenHashService tokenHashService;
    @Mock
    private AccessTokenRevocationStore accessTokens;
    @Mock
    private SessionRevocationOutbox sessionRevocations;

    private LogoutUseCase useCase() {
        return new LogoutUseCase(refreshTokenRepository, tokenHashService, accessTokens, sessionRevocations);
    }

    @Test
    void revokesRefreshTokenWhenItExists() {
        RefreshToken storedToken = RefreshToken.builder()
                .id(UUID.randomUUID())
                .familyId(UUID.randomUUID())
                .userId(UUID.randomUUID())
                .tokenHash("hashed-token")
                .expiresAt(LocalDateTime.now().plusHours(1))
                .build();
        when(tokenHashService.hash("refresh-1")).thenReturn("hashed-token");
        when(refreshTokenRepository.findByTokenHash("hashed-token")).thenReturn(Optional.of(storedToken));

        useCase().execute("refresh-1");

        assertThat(storedToken.getRevokedAt()).isNotNull();
        verify(refreshTokenRepository).save(storedToken);
        verify(accessTokens).revokeSession(storedToken.getFamilyId());
        verify(sessionRevocations).sessions(storedToken.getUserId(), List.of(storedToken.getFamilyId()),
                SessionRevocationOutbox.LOGOUT);
    }

    @Test
    void ignoresBlankRefreshToken() {
        useCase().execute(" ");

        verifyNoInteractions(refreshTokenRepository, tokenHashService, sessionRevocations);
    }

    @Test
    void ignoresARefreshTokenThatHasNoStoredRow() {
        when(tokenHashService.hash("unknown")).thenReturn("unknown-hash");
        when(refreshTokenRepository.findByTokenHash("unknown-hash")).thenReturn(Optional.empty());

        useCase().execute("unknown");

        verify(refreshTokenRepository, never()).save(any());
        verifyNoInteractions(sessionRevocations);
    }
}
