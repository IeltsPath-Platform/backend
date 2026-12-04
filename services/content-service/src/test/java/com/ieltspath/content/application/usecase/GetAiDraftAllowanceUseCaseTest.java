package com.ieltspath.content.application.usecase;

import com.ieltspath.content.application.port.AiUsageQuota;
import com.ieltspath.content.application.port.QuestionDraftLimits;
import com.ieltspath.content.domain.vo.AiUsageKind;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class GetAiDraftAllowanceUseCaseTest {
    private final AiUsageQuota quota = mock(AiUsageQuota.class);
    private final Clock clock = Clock.fixed(Instant.parse("2026-12-04T03:00:00Z"), ZoneId.of("UTC"));
    private final UUID author = UUID.randomUUID();

    private GetAiDraftAllowanceUseCase useCase(int limit) {
        return new GetAiDraftAllowanceUseCase(quota, new QuestionDraftLimits() {
            @Override public int maxItemsPerRequest() { return 20; }
            @Override public int dailyLimit() { return limit; }
        }, clock);
    }

    @Test
    void whatIsLeftIsTheLimitMinusWhatWasUsedToday() {
        when(quota.used(author, LocalDate.of(2026, 12, 4), AiUsageKind.AI)).thenReturn(7);

        var result = useCase(20).execute(author);

        assertEquals(20, result.limit());
        assertEquals(7, result.used());
        assertEquals(13, result.remaining());
    }

    @Test
    void nothingIsLeftWhenMoreWasUsedThanTheLimit() {
        when(quota.used(author, LocalDate.of(2026, 12, 4), AiUsageKind.AI)).thenReturn(25);

        assertEquals(0, useCase(20).execute(author).remaining());
    }
}
