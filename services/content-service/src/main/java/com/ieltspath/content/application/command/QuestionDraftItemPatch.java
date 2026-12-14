package com.ieltspath.content.application.command;

import java.util.List;
import java.util.Map;

/**
 * Changes to one draft item. A field left null stays as it is; {@code options}, {@code distractors} and
 * {@code checklist} replace the whole list or map when given, so an empty map clears the error codes. The fields after
 * {@code accepted} belong to a short writing item; a blank {@code hint} or {@code chartFacts} clears it.
 */
public record QuestionDraftItemPatch(
        String stem,
        String explanation,
        List<Option> options,
        String correct,
        Map<String, String> distractors,
        List<String> accepted,
        String hint,
        String format,
        Integer minWords,
        Integer maxWords,
        String chartFacts,
        List<ChecklistItem> checklist
) {
    public record Option(String optionKey, String content) {
    }

    public record ChecklistItem(String code, String knowledgePointCode, String criterion, Boolean required) {
    }

    public QuestionDraftItemPatch(String stem, String explanation, List<Option> options, String correct,
                                  Map<String, String> distractors, List<String> accepted) {
        this(stem, explanation, options, correct, distractors, accepted, null, null, null, null, null, null);
    }
}
