package com.ieltspath.commonoutbox;

/** The row can never be published, so retrying would only delay the failure: the relay fails it at once. */
public class UnpublishableEventException extends RuntimeException {
    public UnpublishableEventException(String message) {
        super(message);
    }
}
