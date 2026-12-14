package com.ieltspath.library.api.controller;
import com.ieltspath.library.application.usecase.ReorderVocabularySetUseCase;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import java.util.*;
@RestController @RequiredArgsConstructor @PreAuthorize("hasRole('CONTENT_AUTHOR')")
public class VocabularySetOrderController {
    private final ReorderVocabularySetUseCase reorder;
    @PutMapping("/api/content/admin/vocabulary/sets/{id}/items/order")
    public void reorder(@PathVariable UUID id,@RequestBody List<UUID> senseIds){reorder.execute(id,senseIds);}
}
