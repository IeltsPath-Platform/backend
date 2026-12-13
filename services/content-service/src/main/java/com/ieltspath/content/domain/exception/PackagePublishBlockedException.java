package com.ieltspath.content.domain.exception;

import java.util.List;
import java.util.stream.Collectors;

/** Publishing was refused for more than one reason; the author is told all of them at once. */
public class PackagePublishBlockedException extends ContentDomainException {
    private final List<RuntimeException> causes;

    public PackagePublishBlockedException(List<? extends RuntimeException> causes) {
        super("Chưa xuất bản được, còn " + causes.size() + " lỗi cần sửa: "
                + causes.stream().map(cause -> withoutFinalStop(cause.getMessage()))
                .collect(Collectors.joining("; ", "", ".")));
        this.causes = List.copyOf(causes);
    }

    private static String withoutFinalStop(String message) {
        return message.endsWith(".") ? message.substring(0, message.length() - 1) : message;
    }

    /** The refusals in the order the checks ran. */
    public List<RuntimeException> causes() { return causes; }

    /** The stable code of one refusal, as a client would receive it on its own. */
    public static String codeOf(RuntimeException cause) {
        if (cause instanceof QuestionAlreadyUsedException) return "QUESTION_ALREADY_USED";
        if (cause instanceof QuestionPurposeMismatchException) return "QUESTION_PURPOSE_MISMATCH";
        if (cause instanceof QuestionNotPublishedException) return "QUESTION_NOT_PUBLISHED";
        if (cause instanceof InvalidPackageLessonException) return "INVALID_PACKAGE_LESSON";
        if (cause instanceof InvalidContentStateException state) {
            return state.getCode() == null ? "INVALID_CONTENT_STATE" : state.getCode();
        }
        return "INVALID_CONTENT_STATE";
    }
}
