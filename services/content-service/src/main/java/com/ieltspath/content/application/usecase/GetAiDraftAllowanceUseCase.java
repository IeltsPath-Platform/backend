package com.ieltspath.content.application.usecase;

import com.ieltspath.content.application.port.AiUsageQuota;
import com.ieltspath.content.application.port.QuestionDraftLimits;
import com.ieltspath.content.application.result.AiDraftAllowanceResult;
import com.ieltspath.content.domain.vo.AiUsageKind;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDate;
import java.util.UUID;

/** How many AI generation requests an author may still make today. */
@Service
public class GetAiDraftAllowanceUseCase {
    private final AiUsageQuota quota;
    private final QuestionDraftLimits limits;
    private final Clock clock;

    public GetAiDraftAllowanceUseCase(AiUsageQuota quota, QuestionDraftLimits limits, Clock clock) {
        this.quota = quota;
        this.limits = limits;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public AiDraftAllowanceResult execute(UUID author) {
        int limit = limits.dailyLimit();
        int used = quota.used(author, LocalDate.now(clock), AiUsageKind.AI);
        return new AiDraftAllowanceResult(limit, used, Math.max(0, limit - used));
    }
}
