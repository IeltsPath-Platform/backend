package com.ieltspath.library.application.exception;

import java.util.Map;

/** A refusal in the study flow: a stable {@code code}, a {@link Kind}, a sentence and string details. */
public class StudyRequestException extends RuntimeException {
    /** What kind of refusal it is; the API layer decides the HTTP status of each kind. */
    public enum Kind {
        /** The request does not fit what the unit or the data allows. */
        INVALID,
        /** The thing asked for does not exist. */
        NOT_FOUND,
        /** The thing is in a state that does not allow this. */
        CONFLICT,
        /** The request is well formed but its content cannot be accepted. */
        REJECTED,
        /** The learner has not enough points for what they asked. */
        PAYMENT_REQUIRED,
        /** A service the operation needs is not available right now. */
        UNAVAILABLE
    }

    private final Kind kind;
    private final String code;
    private final Map<String, String> details;
    public StudyRequestException(Kind kind, String code, String message) { this(kind, code, message, Map.of()); }
    public StudyRequestException(Kind kind, String code, String message, Map<String, String> details) {
        super(message); this.kind = kind; this.code = code; this.details = Map.copyOf(details);
    }
    public Kind kind() { return kind; }
    public String code() { return code; }
    public Map<String, String> details() { return details; }
    public static StudyRequestException conflict(String code, String message) { return new StudyRequestException(Kind.CONFLICT, code, message); }
    public static StudyRequestException missing(String code) { return new StudyRequestException(Kind.NOT_FOUND, code, "Không tìm thấy nội dung học."); }
}
