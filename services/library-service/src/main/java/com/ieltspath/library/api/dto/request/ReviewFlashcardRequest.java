package com.ieltspath.library.api.dto.request;

import jakarta.validation.constraints.NotNull;

import java.util.UUID;

public record ReviewFlashcardRequest(
        @NotNull(message = "Kết quả ôn tập không được để trống") Boolean correct,
        @NotNull(message = "Mã yêu cầu không được để trống") UUID requestId,
        UUID sessionId
) {
}
