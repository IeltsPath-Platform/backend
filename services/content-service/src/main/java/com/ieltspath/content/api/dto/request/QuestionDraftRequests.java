package com.ieltspath.content.api.dto.request;

import com.ieltspath.content.application.command.QuestionDraftItemPatch;
import com.ieltspath.content.domain.vo.QuestionDifficulty;
import com.ieltspath.content.domain.vo.QuestionType;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.List;
import java.util.Map;
import java.util.UUID;

public final class QuestionDraftRequests {

    private QuestionDraftRequests() {
    }

    public record Request(
            @NotNull UUID knowledgePointId,
            @NotNull QuestionType questionType,
            @Min(1) int count,
            QuestionDifficulty difficulty,
            @Size(max = 500, message = "Hướng dẫn thêm không được dài quá 500 ký tự") String instructions,
            UUID lessonId,
            UUID blockId,
            UUID sourceAssetId,
            /* Short writing only. */
            @Size(max = 20) String format,
            Integer minWords,
            Integer maxWords
    ) {
        public Request(UUID knowledgePointId, QuestionType questionType, int count, QuestionDifficulty difficulty,
                       String instructions) {
            this(knowledgePointId, questionType, count, difficulty, instructions, null, null, null);
        }

        public Request(UUID knowledgePointId, QuestionType questionType, int count, QuestionDifficulty difficulty,
                       String instructions, UUID lessonId, UUID blockId) {
            this(knowledgePointId, questionType, count, difficulty, instructions, lessonId, blockId, null);
        }

        public Request(UUID knowledgePointId, QuestionType questionType, int count, QuestionDifficulty difficulty,
                       String instructions, UUID lessonId, UUID blockId, UUID sourceAssetId) {
            this(knowledgePointId, questionType, count, difficulty, instructions, lessonId, blockId, sourceAssetId,
                    null, null, null);
        }
    }

    /** Fields left out stay as they are; see {@code QuestionDraftItemPatch}. */
    public record ItemPatch(
            @Size(max = 4000) String stem,
            @Size(max = 4000) String explanation,
            @Size(max = 6) List<@Valid Option> options,
            @Size(max = 100) String correct,
            Map<@Size(max = 100) String, @Size(max = 100) String> distractors,
            @Size(max = 20) List<@Size(max = 500) String> accepted,
            @Size(max = 500) String hint,
            @Size(max = 20) String format,
            Integer minWords,
            Integer maxWords,
            @Size(max = 2000) String chartFacts,
            @Size(max = 10) List<@Valid ChecklistItem> checklist
    ) {
        public record ChecklistItem(@Size(max = 100) String code, @NotNull @Size(max = 100) String knowledgePointCode,
                                    @NotNull @Size(max = 500) String criterion, Boolean required) {
        }

        public record Option(@NotNull @Size(max = 100) String optionKey, @NotNull @Size(max = 4000) String content) {
        }

        public QuestionDraftItemPatch toCommand() {
            return new QuestionDraftItemPatch(stem, explanation,
                    options == null ? null : options.stream()
                            .map(option -> new QuestionDraftItemPatch.Option(option.optionKey(), option.content()))
                            .toList(),
                    correct, distractors, accepted, hint, format, minWords, maxWords, chartFacts,
                    checklist == null ? null : checklist.stream()
                            .map(item -> new QuestionDraftItemPatch.ChecklistItem(item.code(), item.knowledgePointCode(),
                                    item.criterion(), item.required()))
                            .toList());
        }
    }

    /** Stable item identifiers and the revision shown to the author. */
    public record Approve(@NotEmpty List<UUID> itemIds, @Min(0) int revision, boolean createNewBlock) {
        public Approve(List<UUID> itemIds, int revision) { this(itemIds, revision, false); }
    }
}
