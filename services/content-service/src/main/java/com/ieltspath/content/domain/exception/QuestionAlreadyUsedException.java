package com.ieltspath.content.domain.exception;

import com.ieltspath.content.domain.vo.QuestionUsageConflict;

import java.util.List;

/** A question cannot be published for more than one lesson or learning/test package. */
public class QuestionAlreadyUsedException extends ContentDomainException {
    private final List<QuestionUsageConflict> conflicts;

    public QuestionAlreadyUsedException(List<QuestionUsageConflict> conflicts) {
        super("Có câu hỏi đã được dùng ở bài học hoặc gói khác. Vui lòng chọn câu hỏi khác.");
        this.conflicts = conflicts.stream().limit(10).toList();
    }

    public List<QuestionUsageConflict> getConflicts() { return conflicts; }
}
