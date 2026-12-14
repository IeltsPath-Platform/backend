package com.ieltspath.library.api.dto.request;

import com.ieltspath.library.domain.vo.PartOfSpeech;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.List;

public record BulkVocabularyRequest(
        @NotEmpty(message = "Danh sách từ vựng không được để trống")
        @Size(max = 200, message = "Danh sách từ vựng không được vượt quá 200 mục")
        List<@NotNull @Valid Entry> entries
) {

    public record Entry(
            @NotBlank(message = "Từ gốc không được để trống")
            @Size(max = 255, message = "Từ gốc không được vượt quá 255 ký tự")
            String lemma,

            @Size(max = 255, message = "Phiên âm IPA không được vượt quá 255 ký tự")
            String ipa,

            @NotNull(message = "Từ loại không được để trống")
            PartOfSpeech partOfSpeech,

            @Size(max = 2000, message = "Định nghĩa tiếng Anh không được vượt quá 2000 ký tự")
            String englishDefinition,

            @NotBlank(message = "Nghĩa tiếng Việt không được để trống")
            @Size(max = 2000, message = "Nghĩa tiếng Việt không được vượt quá 2000 ký tự")
            String vietnameseMeaning,

            @NotBlank(message = "Câu ví dụ không được để trống")
            @Size(max = 2000, message = "Câu ví dụ không được vượt quá 2000 ký tự")
            String exampleSentence
    ) {}
}
