package com.ieltspath.access.application.exception;

import java.util.Map;

/**
 * A refusal in the key distribution flow that the screens act on: a stable {@code code}, the kind of refusal (the API
 * layer decides which HTTP status a kind has), a sentence for people and string details such as how many keys are left.
 * Details never carry a key code.
 */
public class KeyDistributionException extends RuntimeException {
    /** What kind of refusal it is. */
    public enum Kind {
        /** The request itself is malformed. */
        INVALID,
        /** The thing asked for does not exist. */
        NOT_FOUND,
        /** The thing exists but is in a state that does not allow this. */
        CONFLICT,
        /** The request is well formed but the people or things it names do not qualify. */
        REJECTED,
        /** Something the operation needs is not available right now. */
        UNAVAILABLE
    }

    private final Kind kind;
    private final String code;
    private final Map<String, String> details;

    public KeyDistributionException(Kind kind, String code, String message) {
        this(kind, code, message, Map.of());
    }

    public KeyDistributionException(Kind kind, String code, String message, Map<String, String> details) {
        super(message);
        this.kind = kind;
        this.code = code;
        this.details = details == null ? Map.of() : details;
    }

    public Kind kind() { return kind; }
    public String code() { return code; }
    public Map<String, String> details() { return details; }

    public static KeyDistributionException notEnoughKeys(int available) {
        return new KeyDistributionException(Kind.CONFLICT, "NOT_ENOUGH_KEYS",
                "Không đủ key sẵn sàng để thực hiện. Hiện còn " + available + " key.",
                Map.of("available", String.valueOf(available)));
    }

    public static KeyDistributionException noKeyAvailable() {
        return new KeyDistributionException(Kind.CONFLICT, "NO_KEY_AVAILABLE",
                "Hết key của gói này. Hãy nhờ Quản lý bán hàng phân bổ thêm.");
    }

    public static KeyDistributionException keyNotFound() {
        return new KeyDistributionException(Kind.NOT_FOUND, "KEY_NOT_FOUND", "Không tìm thấy key này.");
    }

    public static KeyDistributionException batchNotFound() {
        return new KeyDistributionException(Kind.NOT_FOUND, "BATCH_NOT_FOUND", "Không tìm thấy đợt key này.");
    }

    public static KeyDistributionException codeNotStored() {
        return new KeyDistributionException(Kind.CONFLICT, "CODE_NOT_STORED",
                "Key này không có mã lưu trong hệ thống nên không xem lại được.");
    }

    public static KeyDistributionException keyNotIssued() {
        return new KeyDistributionException(Kind.CONFLICT, "KEY_NOT_ISSUED",
                "Key chưa được phát nên chưa xem được mã. Hãy phát key trước.");
    }

    public static KeyDistributionException saleNotEligible() {
        return new KeyDistributionException(Kind.REJECTED, "SALE_NOT_ELIGIBLE",
                "Người được chọn không phải nhân viên bán hàng đang hoạt động.");
    }

    /** The stored code could not be read back, e.g. the secret changed since it was written. Whatever was taken is rolled back. */
    public static KeyDistributionException codeUnreadable() {
        return new KeyDistributionException(Kind.UNAVAILABLE, "CODE_UNREADABLE",
                "Không đọc được mã key đã lưu. Hãy báo quản trị viên kiểm tra khóa mã hóa.");
    }

    public static KeyDistributionException cipherUnavailable() {
        return new KeyDistributionException(Kind.UNAVAILABLE, "KEY_CODE_CIPHER_UNAVAILABLE",
                "Hệ thống chưa cấu hình khóa mã hóa key nên chưa thực hiện được thao tác này.");
    }
}
