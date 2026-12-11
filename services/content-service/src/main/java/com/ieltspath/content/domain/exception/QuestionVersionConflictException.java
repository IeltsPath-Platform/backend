package com.ieltspath.content.domain.exception;

public class QuestionVersionConflictException extends ContentDomainException {
    public QuestionVersionConflictException() {
        super("Số phiên bản câu hỏi đã tồn tại. Vui lòng tải lại và chọn số phiên bản khác.");
    }
}
