package com.ieltspath.library.api.dto.request;

import com.ieltspath.library.domain.vo.CefrLevel;
import com.ieltspath.library.domain.vo.PartOfSpeech;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;

import java.util.UUID;

public record AddVocabularySenseRequest(
        @NotNull(message = "Từ loại không được để trống")
        PartOfSpeech partOfSpeech,

        String englishDefinition,

        @NotBlank(message = "Nghĩa tiếng Việt không được để trống")
        String vietnameseMeaning,

        @NotBlank(message = "Câu ví dụ không được để trống")
        String exampleSentence,

        String imageUrl,
        int sortOrder,

        @Pattern(regexp = CatalogRequestValues.CEFR_OR_EMPTY, message = "Trình độ CEFR phải thuộc A1, A2, B1, B2, C1 hoặc C2")
        String cefrLevel,

        @Pattern(regexp = CatalogRequestValues.UUID_OR_EMPTY, message = "Mã chủ đề không hợp lệ")
        String topicId
) {
    public CefrLevel cefr() {
        return CatalogRequestValues.cefr(cefrLevel);
    }

    public UUID topicUuid() {
        return CatalogRequestValues.uuid(topicId);
    }
}
