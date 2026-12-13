package com.ieltspath.content.domain.exception;

import com.ieltspath.content.domain.vo.QuestionPurpose;

import java.util.List;
import java.util.stream.Collectors;

/** A package can only publish questions intended for its learning or exam purpose. */
public class QuestionPurposeMismatchException extends ContentDomainException {
    public QuestionPurposeMismatchException(QuestionPurpose requiredPurpose, List<String> questionCodes) {
        super("Gói chỉ xuất bản được câu hỏi có mục đích " + label(requiredPurpose) + ". Câu sai mục đích: "
                + questionCodes.stream().limit(10).collect(Collectors.joining(", ")) + ".");
    }

    private static String label(QuestionPurpose purpose) {
        return switch (purpose) {
            case LEARNING -> "Bài học";
            case EXAM -> "Bài thi";
            case PLACEMENT -> "Xếp lớp";
        };
    }
}
