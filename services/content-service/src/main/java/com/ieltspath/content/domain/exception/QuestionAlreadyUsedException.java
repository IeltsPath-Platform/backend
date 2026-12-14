package com.ieltspath.content.domain.exception;

import com.ieltspath.content.domain.vo.QuestionUsageConflict;

import java.util.List;
import java.util.Objects;
import java.util.stream.Collectors;

/** A question cannot be published for more than one lesson or learning/test package. */
public class QuestionAlreadyUsedException extends ContentDomainException {
    private final List<QuestionUsageConflict> conflicts;

    public QuestionAlreadyUsedException(List<QuestionUsageConflict> conflicts) {
        super("Có câu hỏi đã được dùng ở bài học hoặc gói khác. Vui lòng chọn câu hỏi khác." + codes(conflicts));
        this.conflicts = conflicts.stream().limit(10).toList();
    }

    /** Only the question codes: which lesson or package owns each one stays in the machine-readable details. */
    private static String codes(List<QuestionUsageConflict> conflicts) {
        String codes = conflicts.stream().map(QuestionUsageConflict::questionCode).filter(Objects::nonNull)
                .distinct().limit(10).collect(Collectors.joining(", "));
        return codes.isEmpty() ? "" : " Câu đang được dùng: " + codes + ".";
    }

    public List<QuestionUsageConflict> getConflicts() { return conflicts; }
}
