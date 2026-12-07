package com.ieltspath.access.api.controller;

import com.ieltspath.access.api.dto.response.HumanGradingCreditResponse;
import com.ieltspath.access.application.command.ConsumeHumanGradingCreditCommand;
import com.ieltspath.access.application.command.RefundHumanGradingCreditCommand;
import com.ieltspath.access.application.usecase.ConsumeHumanGradingCreditUseCase;
import com.ieltspath.commonsecurity.currentuser.CurrentUserProvider;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.nio.charset.StandardCharsets;
import java.util.UUID;

/** Background recovery acts on a persisted learner intent; only Assessment's service identity may do so. */
@RestController
@RequestMapping("/internal/access/mock-examiner-credits")
@PreAuthorize("hasRole('CUSTOMER')")
public class InternalMockExaminerCreditController {
    private static final UUID ASSESSMENT = UUID.nameUUIDFromBytes("assessment-service".getBytes(StandardCharsets.UTF_8));
    private final CurrentUserProvider currentUser;
    private final ConsumeHumanGradingCreditUseCase credits;

    public InternalMockExaminerCreditController(CurrentUserProvider currentUser, ConsumeHumanGradingCreditUseCase credits) {
        this.currentUser = currentUser;
        this.credits = credits;
    }

    public record Request(@NotNull UUID userId, @NotNull UUID creditKey) {}

    @PostMapping("/consume")
    public HumanGradingCreditResponse consume(@Valid @RequestBody Request request) {
        requireAssessment();
        var result = credits.consumeMock(new ConsumeHumanGradingCreditCommand(request.userId(), request.creditKey()));
        return new HumanGradingCreditResponse(request.creditKey(), result.remainingCredits(), result.charged());
    }

    @PostMapping("/close")
    public HumanGradingCreditResponse close(@Valid @RequestBody Request request) {
        requireAssessment();
        int remaining = credits.closeMock(new RefundHumanGradingCreditCommand(request.userId(), request.creditKey()));
        return new HumanGradingCreditResponse(request.creditKey(), remaining, false);
    }

    private void requireAssessment() {
        if (!ASSESSMENT.equals(currentUser.requireUserId())) {
            throw new AccessDeniedException("Chỉ dịch vụ đánh giá được xử lý lượt chấm thi thử.");
        }
    }
}
