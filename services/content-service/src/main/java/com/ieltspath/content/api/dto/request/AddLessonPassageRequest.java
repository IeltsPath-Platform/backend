package com.ieltspath.content.api.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record AddLessonPassageRequest(
        @NotBlank(message = "Cần nhập nội dung bài đọc.")
        @Size(max = 50_000, message = "Bài đọc không được dài quá 50.000 ký tự.")
        String text) {
}
