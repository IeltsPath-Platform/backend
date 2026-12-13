package com.ieltspath.user.application.exception;

import java.time.Duration;

public class LoginRateLimitedException extends RuntimeException {
    private final Duration retryAfter;

    public LoginRateLimitedException(Duration retryAfter) {
        super("Bạn đã thử đăng nhập sai quá nhiều lần. Vui lòng thử lại sau " + waitText(normalize(retryAfter)) + ".");
        this.retryAfter = normalize(retryAfter);
    }

    public Duration retryAfter() {
        return retryAfter;
    }

    private static Duration normalize(Duration retryAfter) {
        return retryAfter == null || retryAfter.isNegative() || retryAfter.isZero()
                ? Duration.ofSeconds(1) : retryAfter;
    }

    /** Minutes are rounded up so the learner is never told to come back while the lock still holds. */
    private static String waitText(Duration wait) {
        long seconds = wait.toSeconds() + (wait.toNanosPart() > 0 ? 1 : 0);
        return seconds < 60 ? seconds + " giây" : (seconds + 59) / 60 + " phút";
    }
}
