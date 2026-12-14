package com.ieltspath.user.application.usecase;

import com.ieltspath.search.*;
import com.ieltspath.user.application.port.*;
import com.ieltspath.user.application.result.*;
import com.ieltspath.user.domain.aggregate.User;
import com.ieltspath.user.domain.vo.*;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import java.time.Instant;
import java.util.Set;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class SearchUsersUseCase {
    private final UserSearchReader reader;
    private static final Set<String> EVENTS = Set.of("PASSWORD_CHANGED", "PASSWORD_RESET", "PASSWORD_SET",
            "GOOGLE_LINKED", "GOOGLE_UNLINKED", "GOOGLE_PASSWORD_CLEARED", "SESSION_REVOKED", "SESSIONS_REVOKED_ALL",
            "REFRESH_REUSE_DETECTED", "REAUTH_SUCCEEDED", "REAUTH_FAILED", "ACCOUNT_STATUS_CHANGED", "ROLE_CHANGED",
            "ADMIN_USER_CREATED", "ACCOUNT_DELETED");
    public CursorPage<User> users(SearchRequest query, String principal, String role, String status, UUID excludeId) {
        try { if (role != null) RoleName.valueOf(role); if (status != null) UserStatus.valueOf(status); }
        catch (IllegalArgumentException invalid) { throw new InvalidSearchException("INVALID_FILTER", "Vai trò hoặc trạng thái tài khoản không hợp lệ."); }
        return reader.users(query.withSort("CREATED_DESC", Set.of("CREATED_DESC", "CREATED_ASC", "NAME_ASC", "NAME_DESC")), principal, role, status, excludeId);
    }
    public CursorPage<AuthAuditEventResult> events(SearchRequest query, String principal, UUID id, String eventType, Instant from, Instant to) {
        dates(from, to);
        if (eventType != null && !EVENTS.contains(eventType)) throw new InvalidSearchException("INVALID_FILTER", "Loại sự kiện bảo mật không hợp lệ.");
        return reader.events(query.withSort("CREATED_DESC", Set.of("CREATED_DESC", "CREATED_ASC")), principal, id, eventType, from, to);
    }
    public CursorPage<LoginHistoryResult> logins(SearchRequest query, String principal, UUID id, Boolean success, Instant from, Instant to) {
        dates(from, to);
        return reader.logins(query.withSort("CREATED_DESC", Set.of("CREATED_DESC", "CREATED_ASC")), principal, id, success, from, to);
    }
    public CursorPage<SalesStaffReader.SalesAccount> sales(SearchRequest query, String principal, Boolean active) {
        return reader.sales(query.withSort("NAME_ASC", Set.of("NAME_ASC", "NAME_DESC")), principal, active);
    }
    private static void dates(Instant from, Instant to) {
        if (from != null && to != null && !from.isBefore(to)) throw new InvalidSearchException("INVALID_RANGE", "Thời điểm bắt đầu phải trước thời điểm kết thúc.");
    }
    public java.util.List<SalesStaffReader.SalesAccount> salesByIds(java.util.List<UUID> ids) {
        if (ids == null || ids.isEmpty() || ids.size() > 50 || ids.stream().anyMatch(java.util.Objects::isNull))
            throw new InvalidSearchException("INVALID_IDS", "Vui lòng chọn từ 1 đến 50 nhân viên.");
        return reader.salesByIds(ids.stream().distinct().toList());
    }
}
