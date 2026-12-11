package com.ieltspath.library.domain.exception;

import java.util.UUID;

public class VocabularyNotFoundException extends ContentDomainException {
    public VocabularyNotFoundException(UUID id) {
        super("Không tìm thấy từ vựng");
    }

    public VocabularyNotFoundException(String lemma) {
        super("Không tìm thấy từ vựng");
    }
}
