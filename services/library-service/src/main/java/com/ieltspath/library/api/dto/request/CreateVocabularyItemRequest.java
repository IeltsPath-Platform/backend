package com.ieltspath.library.api.dto.request;

import com.ieltspath.library.domain.catalog.VocabularyItemDetails;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * A new word. The US/UK IPA and audio are optional and are stored with the word itself, in the same transaction, so the
 * word is never saved without the pronunciation the author entered.
 */
public record CreateVocabularyItemRequest(
        @NotBlank(message = "Từ gốc không được để trống")
        @Size(max = 255, message = "Từ gốc không được vượt quá 255 ký tự")
        String lemma,

        String ipa,
        String pronunciationAudioReference,

        @Size(max = 255, message = "Phiên âm Anh-Mỹ không được vượt quá 255 ký tự") String ipaUs,
        @Size(max = 255, message = "Phiên âm Anh-Anh không được vượt quá 255 ký tự") String ipaUk,
        @Size(max = 500, message = "Đường dẫn âm thanh Anh-Mỹ không được vượt quá 500 ký tự") String audioUsReference,
        @Size(max = 500, message = "Đường dẫn âm thanh Anh-Anh không được vượt quá 500 ký tự") String audioUkReference
) {
    /** The dictionary fields of the word. A new word has no frequency rank, academic-list flag or word family yet. */
    public VocabularyItemDetails toDictionary() {
        return new VocabularyItemDetails(ipaUk, ipaUs, audioUkReference, audioUsReference, null, false, null);
    }
}
