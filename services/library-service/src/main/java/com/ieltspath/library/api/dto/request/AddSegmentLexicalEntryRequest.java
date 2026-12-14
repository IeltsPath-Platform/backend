package com.ieltspath.library.api.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

import java.util.UUID;

public record AddSegmentLexicalEntryRequest(
        @NotNull(message = "Mã nghĩa từ không được để trống")
        UUID vocabularySenseId,

        @NotBlank(message = "Từ hiển thị không được để trống")
        String surfaceText,

        int startChar,
        int endChar,
        int sortOrder
) {}
