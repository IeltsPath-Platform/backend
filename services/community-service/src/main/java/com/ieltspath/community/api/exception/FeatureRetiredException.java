package com.ieltspath.community.api.exception;

/**
 * A community route that took free text, images, comments or reports. The feed now holds only verified share cards, so
 * these routes answer 410 Gone for one release, telling older clients what to do instead, before they are removed.
 */
public class FeatureRetiredException extends RuntimeException {
    public static final String CODE = "FEATURE_RETIRED";

    public FeatureRetiredException() {
        super("Tính năng này đã ngừng. Bạn có thể chia sẻ thành tích học tập lên bảng tin.");
    }
}
