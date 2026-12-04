package com.ieltspath.community.domain.vo;

import com.ieltspath.community.domain.exception.CommunityException;

import java.time.Instant;
import java.util.regex.Pattern;

/**
 * What a template post shows: the kind of achievement, its code, the count it asks for and when it was reached. Every
 * value comes from Learning, never from the learner, and the client builds the visible words from the code.
 */
public record ShareCard(String type, String code, Integer value, Instant achievedAt) {
    private static final Pattern CODE = Pattern.compile("[A-Z][A-Z0-9_]{0,63}");

    public ShareCard {
        if (type == null || !CODE.matcher(type).matches() || type.length() > 32
                || code == null || !CODE.matcher(code).matches()) {
            throw new CommunityException("Mã thành tích không hợp lệ");
        }
        if (achievedAt == null) throw new CommunityException("Thiếu thời điểm đạt thành tích");
        if (value != null && value < 0) throw new CommunityException("Số liệu thành tích không hợp lệ");
    }
}
