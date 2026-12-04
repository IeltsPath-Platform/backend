package com.ieltspath.community.api.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/** The achievement to share, such as type BADGE and code STREAK_30. */
public record ShareAchievementRequest(
        @NotBlank(message = "Vui lòng chọn loại thành tích")
        @Size(max = 32, message = "Loại thành tích không hợp lệ")
        @Pattern(regexp = "[A-Z][A-Z0-9_]*", message = "Loại thành tích không hợp lệ")
        String type,
        @NotBlank(message = "Vui lòng chọn thành tích cần chia sẻ")
        @Size(max = 64, message = "Mã thành tích không hợp lệ")
        @Pattern(regexp = "[A-Z][A-Z0-9_]*", message = "Mã thành tích không hợp lệ")
        String code
) {}
