package com.ieltspath.library.application.port;
import java.util.List;
import java.util.UUID;
public interface VocabularySetOrderStore {
    void reorderVisible(UUID setId,List<UUID> senseIds);
}
