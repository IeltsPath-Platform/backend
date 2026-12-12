package com.ieltspath.content.api.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.List;
import java.util.UUID;

/** {@code knowledgePointIds}, when given, are the points of the lesson the passage is meant for. */
public record AddLessonPassageRequest(
        @NotBlank(message = "Cần nhập nội dung bài đọc.")
        @Size(max = 50_000, message = "Bài đọc không được dài quá 50.000 ký tự.")
        String text,
        @Size(max = 50, message = "Chỉ gắn được tối đa 50 điểm kiến thức.") List<@NotNull UUID> knowledgePointIds) {
}
