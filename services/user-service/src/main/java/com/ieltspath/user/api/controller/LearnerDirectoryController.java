package com.ieltspath.user.api.controller;

import com.ieltspath.user.api.dto.response.LearnerDirectoryResponse;
import com.ieltspath.user.application.usecase.GetUsersPageUseCase;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Lets the sales manager find the learner whose points they are about to adjust. */
@RestController
@RequestMapping("/api/users/learners")
@RequiredArgsConstructor
@PreAuthorize("hasRole('STAFF_MANAGER')")
public class LearnerDirectoryController {

    private final GetUsersPageUseCase getUsersPageUseCase;

    @GetMapping
    public LearnerDirectoryResponse learners(@RequestParam(name = "page", defaultValue = "0") int page,
                                             @RequestParam(name = "size", defaultValue = "10") int size,
                                             @RequestParam(name = "search", required = false) String search) {
        var result = getUsersPageUseCase.execute(page, size, "CUSTOMER", null, search, null);
        return new LearnerDirectoryResponse(
                result.content().stream()
                        .map(user -> new LearnerDirectoryResponse.Learner(user.getId(), user.getEmail().value(),
                                user.getFullName(), user.getStatus().name()))
                        .toList(),
                result.page(), result.size(), result.totalElements(), result.totalPages());
    }
}
