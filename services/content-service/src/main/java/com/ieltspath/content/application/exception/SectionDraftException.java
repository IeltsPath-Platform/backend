package com.ieltspath.content.application.exception;

import java.util.Map;

/** A refusal in the section question draft flow: a stable {@code code}, a {@link Kind}, a sentence and details. */
public class SectionDraftException extends RuntimeException {
    /** What kind of refusal it is; the API layer decides the HTTP status of each kind. */
    public enum Kind {
        /** The request does not fit what the draft or version allows. */
        INVALID,
        /** The draft, version or section is in a state that does not allow this. */
        CONFLICT,
        /** The request is well formed but its content cannot be accepted. */
        REJECTED
    }

    private final Kind kind;
    private final String code;
    private final Map<String, Object> details;
    public SectionDraftException(Kind kind, String code, String message, Map<String, Object> details) {
        super(message); this.kind = kind; this.code = code; this.details = details == null ? Map.of() : details;
    }
    public Kind kind() { return kind; }
    public String code() { return code; }
    public Map<String, Object> details() { return details; }
}
