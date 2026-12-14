package com.ieltspath.content.domain.exception;

import com.ieltspath.content.domain.vo.UnpublishedPackageQuestion;

import java.util.List;
import java.util.stream.Collectors;

public class QuestionNotPublishedException extends ContentDomainException {
    private final List<UnpublishedPackageQuestion> questions;

    public QuestionNotPublishedException(List<UnpublishedPackageQuestion> questions) {
        super(message(questions));
        this.questions = List.copyOf(questions);
    }

    private static String message(List<UnpublishedPackageQuestion> questions) {
        return summary(questions) + " Câu cần xử lý: " + questions.stream()
                .map(UnpublishedPackageQuestion::code).distinct().limit(10).collect(Collectors.joining(", ")) + ".";
    }

    private static String summary(List<UnpublishedPackageQuestion> questions) {
        long archived = questions.stream().filter(question -> "ARCHIVED".equals(question.status())).count();
        long drafts = questions.size() - archived;
        if (archived > 0 && drafts > 0) {
            return "Đề còn " + drafts + " câu hỏi nháp và " + archived
                    + " câu hỏi đã lưu trữ. Hãy xuất bản câu nháp và gỡ câu đã lưu trữ khỏi đề.";
        }
        if (archived > 0) {
            return "Đề còn " + archived + " câu hỏi đã lưu trữ. Hãy gỡ các câu đó khỏi đề.";
        }
        return "Đề còn " + drafts + " câu hỏi chưa xuất bản. Xuất bản các câu đó trước.";
    }

    public List<UnpublishedPackageQuestion> questions() { return questions; }
}
