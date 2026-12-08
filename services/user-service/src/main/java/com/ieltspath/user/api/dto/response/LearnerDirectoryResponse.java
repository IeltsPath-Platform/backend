package com.ieltspath.user.api.dto.response;

import java.util.List;
import java.util.UUID;

/** A page of learners with only what is needed to recognise the right one. */
public record LearnerDirectoryResponse(List<Learner> content, int page, int size, long totalElements, int totalPages) {
    public record Learner(UUID id, String email, String fullName, String status) {}
}
