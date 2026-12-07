package com.ieltspath.content.domain.exception;

public class QuestionVersionNotPublishableException extends ContentDomainException {
    public QuestionVersionNotPublishableException() {
        super("Phiên bản câu hỏi chưa đủ điều kiện để xuất bản");
    }

    /** For a refusal that tells the author which part of the version is wrong. */
    protected QuestionVersionNotPublishableException(String message) {
        super(message);
    }
}
