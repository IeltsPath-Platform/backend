package com.ieltspath.user.application.usecase;

import com.ieltspath.user.domain.aggregate.RefreshToken;
import com.ieltspath.user.domain.repository.RefreshTokenRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

@Service
public class ListMySessionsUseCase {
    private final RefreshTokenRepository tokens;
    private final Clock clock;

    @Autowired
    public ListMySessionsUseCase(RefreshTokenRepository tokens) {
        this(tokens, Clock.systemDefaultZone());
    }

    ListMySessionsUseCase(RefreshTokenRepository tokens, Clock clock) {
        this.tokens = tokens;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public List<RefreshToken> execute(UUID userId) {
        return execute(userId, null);
    }

    @Transactional(readOnly = true)
    public List<RefreshToken> execute(UUID userId, UUID currentSessionId) {
        LocalDateTime now = LocalDateTime.now(clock);
        return tokens.findActiveSessions(userId, now, 50).stream()
                .map(token -> currentSessionId != null && currentSessionId.equals(token.getFamilyId())
                        ? token.toBuilder().lastUsedAt(now).build()
                        : token)
                .toList();
    }
}
