package com.ieltspath.access.domain.exception;

/** Points that would put a wallet, or a point product, above the most a wallet may hold. */
public class PointBalanceLimitException extends RuntimeException {

    public PointBalanceLimitException(String message) {
        super(message);
    }
}
