package com.ieltspath.library.api.dto.request;

import com.ieltspath.library.domain.vo.NoteSourceType;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.util.UUID;

public record CreateNoteRequest(
        @NotBlank @Size(max = 255) String title,
        @NotBlank @Size(max = 20000) String body,
        NoteSourceType sourceType,
        UUID sourceReferenceId
) {
    @AssertTrue(message = "Loại nguồn và mã tham chiếu phải đi kèm nhau hoặc cùng để trống")
    public boolean isSourcePairValid() {
        return (sourceType == null) == (sourceReferenceId == null);
    }
}
