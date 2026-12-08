package com.ieltspath.content.domain.exception;

/**
 * A short writing prompt cannot be published because its spec or its checklist is incomplete. It stays a
 * {@link QuestionVersionNotPublishableException}, so callers that only care that publishing was refused keep working,
 * and carries the stable code the author's screen shows a message for.
 */
public class ShortWritingInvalidException extends QuestionVersionNotPublishableException {
    private final String code;

    public ShortWritingInvalidException(String code, String message) {
        super(message);
        this.code = code;
    }

    public String getCode() {
        return code;
    }
}
