package com.ieltspath.library.application.usecase;

import com.ieltspath.library.application.command.AddVocabularySenseCommand;
import com.ieltspath.library.application.port.PronunciationAudioUrls;
import com.ieltspath.library.application.port.VocabularyCatalogStore;
import com.ieltspath.library.application.result.VocabularyItemResult;
import com.ieltspath.library.application.result.VocabularySenseResult;
import com.ieltspath.library.domain.aggregate.VocabularyItem;
import com.ieltspath.library.domain.catalog.VocabularySenseDetails;
import com.ieltspath.library.domain.entity.VocabularySense;
import com.ieltspath.library.domain.exception.InvalidDataException;
import com.ieltspath.library.domain.exception.VocabularyNotFoundException;
import com.ieltspath.library.domain.repository.VocabularyRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
@Transactional
public class AddVocabularySenseUseCase {

    private final VocabularyRepository vocabularyRepository;
    private final VocabularyCatalogStore catalogStore;
    private final PronunciationAudioUrls audioUrls;

    public AddVocabularySenseUseCase(VocabularyRepository vocabularyRepository,
                                     VocabularyCatalogStore catalogStore,
                                     PronunciationAudioUrls audioUrls) {
        this.vocabularyRepository = vocabularyRepository;
        this.catalogStore = catalogStore;
        this.audioUrls = audioUrls;
    }

    public VocabularyItemResult execute(AddVocabularySenseCommand command) {
        VocabularyItem item = vocabularyRepository.findById(command.vocabularyItemId())
                .orElseThrow(() -> new VocabularyNotFoundException(command.vocabularyItemId()));
        if (command.topicId() != null && !catalogStore.topicExists(command.topicId())) {
            throw new InvalidDataException("Mã chủ đề không tồn tại.");
        }

        VocabularySense sense = VocabularySense.create(
                command.vocabularyItemId(),
                command.partOfSpeech(),
                command.englishDefinition(),
                command.vietnameseMeaning(),
                command.exampleSentence(),
                command.imageUrl(),
                command.sortOrder()
        );

        item.addSense(sense);
        VocabularyItem saved = vocabularyRepository.save(item);
        if (command.cefrLevel() != null || command.topicId() != null) {
            catalogStore.updateSense(sense.getId(),
                    new VocabularySenseDetails(command.cefrLevel(), command.topicId(), null, null, null, null));
        }

        List<VocabularySenseResult> senseResults = saved.getSenses().stream()
                .map(s -> new VocabularySenseResult(
                        s.getId(),
                        s.getVocabularyItemId(),
                        s.getPartOfSpeech(),
                        s.getEnglishDefinition(),
                        s.getVietnameseMeaning(),
                        s.getExampleSentence(),
                        s.getImageUrl(),
                        s.getSortOrder(),
                        s.getStatus(),
                        s.getCreatedAt(),
                        s.getUpdatedAt()
                ))
                .toList();

        return new VocabularyItemResult(
                saved.getId(),
                saved.getLemma(),
                saved.getNormalizedLemma(),
                saved.getIpa(),
                audioUrls.resolve(saved.preferredAudioReference()),
                saved.getStatus(),
                saved.getCreatedAt(),
                saved.getUpdatedAt(),
                senseResults
        );
    }
}
