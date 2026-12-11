package com.ieltspath.access.application.port;

import java.util.List;
import java.util.UUID;

/** The sales staff accounts, kept by the user service; this service only reads them. */
public interface SaleDirectory {

    /** Every account with the sales role, active or not. Throws {@code DownstreamUnavailableException} when the user service cannot answer. */
    List<SaleAccount> sales();

    default com.ieltspath.search.CursorPage<SaleAccount> search(com.ieltspath.search.SearchRequest query, Boolean active) {
        throw new UnsupportedOperationException("Chưa cấu hình tìm kiếm nhân viên bán hàng.");
    }

    record SaleAccount(UUID id, String displayName, boolean active) {}
    default List<SaleAccount> lookup(List<UUID> ids) {
        throw new UnsupportedOperationException("Chưa cấu hình tra cứu nhân viên bán hàng.");
    }
}
