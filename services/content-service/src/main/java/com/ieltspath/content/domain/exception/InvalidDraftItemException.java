package com.ieltspath.content.domain.exception;

import java.util.List;
import java.util.UUID;

/** An edited draft item breaks a rule a question must follow; {@code reason} is the same code a rejected item carries. */
public class InvalidDraftItemException extends ContentDomainException {

    private final String reason;
    private final List<UUID> itemIds;

    public InvalidDraftItemException(String reason) {
        this(reason, List.of());
    }

    /** An approval refused as a whole: {@code itemIds} names every chosen item with this reason. */
    public InvalidDraftItemException(String reason, List<UUID> itemIds) {
        super("Câu hỏi đã chỉnh sửa chưa dùng được (" + reason + ")");
        this.reason = reason;
        this.itemIds = List.copyOf(itemIds);
    }

    public String getReason() {
        return reason;
    }

    public List<UUID> getItemIds() {
        return itemIds;
    }
}