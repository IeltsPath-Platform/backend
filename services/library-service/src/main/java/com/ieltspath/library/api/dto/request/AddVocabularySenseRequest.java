package com.ieltspath.library.api.dto.request;

import com.ieltspath.library.domain.vo.PartOfSpeech;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

public record AddVocabularySenseRequest(
        @NotNull(message = "Từ loại không được để trống")
        PartOfSpeech partOfSpeech,

        String englishDefinition,

        @NotBlank(message = "Nghĩa tiếng Việt không được để trống")
        String vietnameseMeaning,

        @NotBlank(message = "Câu ví dụ không được để trống")
        String exampleSentence,

        String imageUrl,
        int sortOrder
) {}
