package com.ieltspath.user.application.usecase;

import com.ieltspath.user.domain.aggregate.RefreshToken;
import com.ieltspath.user.domain.repository.RefreshTokenRepository;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class ListMySessionsUseCaseTest {
    private final RefreshTokenRepository tokens = mock(RefreshTokenRepository.class);
    private final Clock clock = Clock.fixed(Instant.parse("2026-12-11T10:30:00Z"), ZoneOffset.UTC);
    private final ListMySessionsUseCase useCase = new ListMySessionsUseCase(tokens, clock);

    @Test
    void currentSessionReportsCurrentTimeAsLastUsedWithoutWritingToDatabase() {
        UUID userId = UUID.randomUUID();
        UUID currentSessionId = UUID.randomUUID();
        UUID otherSessionId = UUID.randomUUID();
        LocalDateTime now = LocalDateTime.now(clock);
        LocalDateTime earlier = now.minusHours(3);
        LocalDateTime yesterday = now.minusDays(1);

        RefreshToken current = RefreshToken.builder()
                .id(UUID.randomUUID())
                .userId(userId)
                .familyId(currentSessionId)
                .sessionStartedAt(earlier)
                .lastUsedAt(earlier)
                .ipAddress("203.0.113.10")
                .userAgent("Mobile")
                .build();
        RefreshToken other = RefreshToken.builder()
                .id(UUID.randomUUID())
                .userId(userId)
                .familyId(otherSessionId)
                .sessionStartedAt(yesterday)
                .lastUsedAt(yesterday)
                .ipAddress("203.0.113.20")
                .userAgent("Web")
                .build();

        when(tokens.findActiveSessions(userId, now, 50)).thenReturn(List.of(current, other));

        List<RefreshToken> result = useCase.execute(userId, currentSessionId);

        assertEquals(2, result.size());
        assertEquals(now, result.get(0).getLastUsedAt());
        assertEquals(earlier, result.get(0).getSessionStartedAt());
        assertEquals(yesterday, result.get(1).getLastUsedAt());
        verify(tokens, never()).save(any());
    }

    @Test
    void keepsStoredLastUsedAtWhenNoCurrentSessionIdIsPresent() {
        UUID userId = UUID.randomUUID();
        LocalDateTime now = LocalDateTime.now(clock);
        LocalDateTime earlier = now.minusHours(2);
        RefreshToken token = RefreshToken.builder()
                .id(UUID.randomUUID())
                .userId(userId)
                .familyId(UUID.randomUUID())
                .sessionStartedAt(earlier)
                .lastUsedAt(earlier)
                .build();

        when(tokens.findActiveSessions(userId, now, 50)).thenReturn(List.of(token));

        List<RefreshToken> result = useCase.execute(userId, null);

        assertEquals(1, result.size());
        assertEquals(earlier, result.get(0).getLastUsedAt());
        verify(tokens, never()).save(any());
    }
}
