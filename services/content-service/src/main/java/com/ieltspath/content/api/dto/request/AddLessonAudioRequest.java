package com.ieltspath.content.api.dto.request;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.List;
import java.util.UUID;

/**
 * {@code mediaReference} is the object key an audio upload returned; {@code knowledgePointIds}, when given, are the
 * points of the lesson the recording is meant for.
 */
public record AddLessonAudioRequest(
        @NotBlank(message = "Cần chọn tệp âm thanh.") @Size(max = 300, message = "Tệp âm thanh không hợp lệ.")
        String mediaReference,
        @NotNull(message = "Cần có thời lượng đoạn nghe.")
        @Min(value = 1, message = "Thời lượng đoạn nghe phải từ 1 đến 7.200 giây.")
        @Max(value = 7200, message = "Thời lượng đoạn nghe phải từ 1 đến 7.200 giây.")
        Integer durationSeconds,
        @NotBlank(message = "Cần nhập transcript.")
        @Size(max = 50_000, message = "Transcript không được dài quá 50.000 ký tự.")
        String transcript,
        @Size(max = 50, message = "Chỉ gắn được tối đa 50 điểm kiến thức.") List<@NotNull UUID> knowledgePointIds) {
}
