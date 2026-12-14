package com.ieltspath.library.api.dto.request;

import com.ieltspath.library.api.dto.AccessLevel;
import com.ieltspath.library.domain.vo.VideoLevel;
import jakarta.validation.constraints.NotBlank;

import java.util.UUID;

public record CreateLearningVideoRequest(
        @NotBlank(message = "Mã video YouTube không được để trống")
        String youtubeVideoId,

        @NotBlank(message = "Đường dẫn YouTube không được để trống")
        String youtubeUrl,

        @NotBlank(message = "Tiêu đề video không được để trống")
        String title,

        String description,
        String thumbnailUrl,
        Integer durationSeconds,
        UUID topicId,
        VideoLevel level,
        AccessLevel accessLevel
) {}
