package com.ieltspath.user.application.port;

import com.ieltspath.search.*;
import com.ieltspath.user.domain.aggregate.User;
import com.ieltspath.user.application.result.AuthAuditEventResult;
import com.ieltspath.user.application.result.LoginHistoryResult;
import java.time.Instant;
import java.util.UUID;

public interface UserSearchReader {
    CursorPage<User> users(SearchRequest request, String principal, String role, String status, UUID excludeId);
    CursorPage<AuthAuditEventResult> events(SearchRequest request, String principal, UUID userId, String eventType, Instant from, Instant to);
    CursorPage<LoginHistoryResult> logins(SearchRequest request, String principal, UUID userId, Boolean success, Instant from, Instant to);
    CursorPage<SalesStaffReader.SalesAccount> sales(SearchRequest request, String principal, Boolean active);
    java.util.List<SalesStaffReader.SalesAccount> salesByIds(java.util.List<UUID> ids);
}
