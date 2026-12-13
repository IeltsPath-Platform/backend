package com.ieltspath.library.application.command;

import com.ieltspath.library.domain.vo.CefrLevel;
import com.ieltspath.library.domain.vo.PartOfSpeech;

import java.util.UUID;

public record AddVocabularySenseCommand(
        UUID vocabularyItemId,
        PartOfSpeech partOfSpeech,
        String englishDefinition,
        String vietnameseMeaning,
        String exampleSentence,
        String imageUrl,
        int sortOrder,
        CefrLevel cefrLevel,
        UUID topicId
) {
    public AddVocabularySenseCommand(UUID vocabularyItemId, PartOfSpeech partOfSpeech, String englishDefinition,
                                     String vietnameseMeaning, String exampleSentence, String imageUrl, int sortOrder) {
        this(vocabularyItemId, partOfSpeech, englishDefinition, vietnameseMeaning, exampleSentence, imageUrl, sortOrder, null, null);
    }
}
