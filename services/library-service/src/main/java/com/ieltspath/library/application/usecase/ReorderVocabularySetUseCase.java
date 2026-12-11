package com.ieltspath.library.application.usecase;
import com.ieltspath.library.application.port.VocabularySetOrderStore;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import java.util.*;
@Service @RequiredArgsConstructor
public class ReorderVocabularySetUseCase {
    private final VocabularySetOrderStore store;
    public void execute(UUID setId,List<UUID> senseIds){
        if(senseIds==null||senseIds.isEmpty()||senseIds.size()>50||senseIds.stream().anyMatch(Objects::isNull)||new HashSet<>(senseIds).size()!=senseIds.size())
            throw new IllegalArgumentException("Vui lòng chọn từ 1 đến 50 nghĩa từ không trùng nhau để sắp xếp.");
        store.reorderVisible(setId,senseIds);
    }
}
