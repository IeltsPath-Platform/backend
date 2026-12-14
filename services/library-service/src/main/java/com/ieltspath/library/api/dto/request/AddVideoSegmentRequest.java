package com.ieltspath.library.api.dto.request;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;

public record AddVideoSegmentRequest(
        @Min(value = 1, message = "Số thứ tự đoạn phải từ 1 trở lên")
        int sequenceNo,

        @Min(value = 0, message = "Thời điểm bắt đầu không được âm")
        int startMs,

        @Min(value = 0, message = "Thời điểm kết thúc không được âm")
        int endMs,

        @NotBlank(message = "Nội dung thoại không được để trống")
        String transcript,

        String translationVi
) {}
