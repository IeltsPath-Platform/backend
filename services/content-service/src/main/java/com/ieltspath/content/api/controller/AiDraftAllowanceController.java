package com.ieltspath.content.api.controller;

import com.ieltspath.commonsecurity.currentuser.CurrentUserProvider;
import com.ieltspath.content.application.usecase.GetAiDraftAllowanceUseCase;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/content/admin/ai-drafts/allowance")
@PreAuthorize("hasRole('CONTENT_AUTHOR')")
public class AiDraftAllowanceController {
    private final GetAiDraftAllowanceUseCase allowance;
    private final CurrentUserProvider currentUser;

    public AiDraftAllowanceController(GetAiDraftAllowanceUseCase allowance, CurrentUserProvider currentUser) {
        this.allowance = allowance;
        this.currentUser = currentUser;
    }

    @GetMapping
    public Allowance get() {
        var result = allowance.execute(currentUser.requireUserId());
        return new Allowance(result.limit(), result.used(), result.remaining());
    }

    public record Allowance(int limit, int used, int remaining) {}
}
