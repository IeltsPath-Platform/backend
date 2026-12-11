package com.ieltspath.user.infrastructure.adapter;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.ieltspath.search.*;
import com.ieltspath.user.application.port.*;
import com.ieltspath.user.application.result.*;
import com.ieltspath.user.domain.aggregate.User;
import com.ieltspath.user.infrastructure.persistence.mapper.UserMapper;
import com.ieltspath.user.infrastructure.persistence.repository.UserJpaRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.*;
import java.util.*;
import java.util.function.Function;
import java.util.stream.Collectors;

@Repository
@RequiredArgsConstructor
@Transactional(readOnly = true, isolation = org.springframework.transaction.annotation.Isolation.REPEATABLE_READ)
public class JdbcUserSearchReader implements UserSearchReader {
    private final JdbcCursorQuery pages;
    private final UserJpaRepository users;
    private final UserMapper userMapper;
    private final ObjectMapper json;
    private final org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate jdbc;
    private static final String MASKED_IP = "CASE WHEN ip_address IS NULL OR btrim(ip_address) = '' THEN NULL "
            + "WHEN strpos(ip_address, ':') > 0 THEN regexp_replace(ip_address, '[^:]*$', '*') "
            + "WHEN ip_address ~ '^[^.]+[.][^.]+[.][^.]+[.][^.]+$' THEN regexp_replace(ip_address, '[^.]*$', '*') ELSE '*' END";

    @Override public CursorPage<User> users(SearchRequest request, String principal, String role, String status, UUID excludeId) {
        var p = params(request);
        String where = "FROM users u WHERE 1=1";
        if (!request.q().isEmpty()) where += " AND (search_fold(u.full_name) LIKE :q ESCAPE '\\' OR search_fold(u.email) LIKE :q ESCAPE '\\' OR u.id::text LIKE :q ESCAPE '\\')";
        if (role != null) { where += " AND EXISTS (SELECT 1 FROM user_roles ur JOIN roles r ON r.id=ur.role_id WHERE ur.user_id=u.id AND r.name=:role)"; p.addValue("role", role); }
        if (status != null) { where += " AND u.status=:status"; p.addValue("status", status); }
        if (excludeId != null) { where += " AND u.id<>:excludeId"; p.addValue("excludeId", excludeId); }
        String field = request.sort().startsWith("NAME") ? "search_fold(u.full_name) COLLATE \"C\"" : "u.created_at";
        var page = pages.page("u.id", where, p, request, scope("users", principal, request, p),
                order(field, request.sort().startsWith("NAME") ? "text" : "timestamp", "u.id", request), (rs,n) -> rs.getObject("id", UUID.class));
        if (page.content().isEmpty()) return page.map(id -> (User)null);
        var found = users.findAllWithRolesByIdIn(page.content()).stream().map(userMapper::toDomain)
                .collect(Collectors.toMap(User::getId, Function.identity()));
        return page.map(found::get);
    }

    @Override public CursorPage<AuthAuditEventResult> events(SearchRequest request, String principal, UUID id, String type, Instant from, Instant to) {
        var p = params(request).addValue("userId", id);
        String where = "FROM auth_audit_events WHERE user_id=:userId" + dates(p, from, to);
        if (type != null) { where += " AND event_type=:eventType"; p.addValue("eventType", type); }
        if (!request.q().isEmpty()) where += " AND (search_fold(event_type) LIKE :q ESCAPE '\\' OR search_fold(correlation_id) LIKE :q ESCAPE '\\' OR search_fold(" + MASKED_IP + ") LIKE :q ESCAPE '\\')";
        return pages.page("id,user_id,event_type," + MASKED_IP + " AS visible_ip,user_agent,correlation_id,detail,created_at", where, p,
                request, scope("auth-events", principal, request, p), order("created_at", "timestamp", "id", request),
                (rs,n) -> new AuthAuditEventResult(rs.getObject("id",UUID.class), id, rs.getString("event_type"), rs.getString("visible_ip"),
                        rs.getString("user_agent"),rs.getString("correlation_id"), detail(rs.getString("detail")),rs.getTimestamp("created_at").toLocalDateTime()));
    }
    @Override public CursorPage<LoginHistoryResult> logins(SearchRequest request, String principal, UUID id, Boolean success, Instant from, Instant to) {
        var p = params(request).addValue("userId", id);
        String where = "FROM login_history WHERE user_id=:userId" + dates(p, from, to);
        if (success != null) { where += " AND success=:success"; p.addValue("success", success); }
        if (!request.q().isEmpty()) where += " AND (search_fold(ip_address) LIKE :q ESCAPE '\\' OR search_fold(user_agent) LIKE :q ESCAPE '\\')";
        return pages.page("id,success,failure_reason,ip_address,user_agent,created_at", where, p, request,
                scope("login-history", principal, request, p), order("created_at", "timestamp", "id", request),
                (rs,n) -> new LoginHistoryResult(rs.getObject("id",UUID.class),rs.getBoolean("success"),rs.getString("failure_reason"),
                        rs.getString("ip_address"),rs.getString("user_agent"),rs.getTimestamp("created_at").toLocalDateTime()));
    }
    @Override public CursorPage<SalesStaffReader.SalesAccount> sales(SearchRequest request, String principal, Boolean active) {
        var p = params(request);
        String name = "COALESCE(NULLIF(btrim(lp.display_name),''),u.full_name)";
        String where = "FROM users u LEFT JOIN learner_profiles lp ON lp.user_id=u.id WHERE EXISTS (SELECT 1 FROM user_roles ur JOIN roles r ON r.id=ur.role_id WHERE ur.user_id=u.id AND r.name='SALES_STAFF')";
        if (active != null) { where += " AND (u.status='ACTIVE')=:active"; p.addValue("active",active); }
        if (!request.q().isEmpty()) where += " AND (search_fold(" + name + ") LIKE :q ESCAPE '\\' OR search_fold(u.email) LIKE :q ESCAPE '\\')";
        return pages.page("u.id," + name + " AS display_name,(u.status='ACTIVE') AS active", where,p,request,
                scope("sales-directory",principal,request,p),order("search_fold(" + name + ") COLLATE \"C\"","text","u.id",request),
                (rs,n) -> new SalesStaffReader.SalesAccount(rs.getObject("id",UUID.class),rs.getString("display_name"),rs.getBoolean("active")));
    }
    private static List<JdbcCursorQuery.Order> order(String field,String type,String id,SearchRequest request) {
        boolean desc = request.sort().endsWith("DESC");
        return List.of(new JdbcCursorQuery.Order(field,type,desc),new JdbcCursorQuery.Order(id,"uuid",desc));
    }
    @Override public List<SalesStaffReader.SalesAccount> salesByIds(List<UUID> ids) {
        return jdbc.query("SELECT u.id,COALESCE(NULLIF(btrim(lp.display_name),''),u.full_name) AS display_name,(u.status='ACTIVE') AS active "
                + "FROM users u LEFT JOIN learner_profiles lp ON lp.user_id=u.id WHERE u.id IN (:ids) "
                + "AND EXISTS(SELECT 1 FROM user_roles ur JOIN roles r ON r.id=ur.role_id WHERE ur.user_id=u.id AND r.name='SALES_STAFF')",
                java.util.Map.of("ids", ids), (rs,n) -> new SalesStaffReader.SalesAccount(rs.getObject("id",UUID.class),rs.getString("display_name"),rs.getBoolean("active")));
    }
    private static MapSqlParameterSource params(SearchRequest request) { return new MapSqlParameterSource("q",SearchText.contains(request.q())); }
    private static String scope(String resource,String principal,SearchRequest request,MapSqlParameterSource p) { return SearchScope.of(resource,principal,request,p.getValues()); }
    private static String dates(MapSqlParameterSource p,Instant from,Instant to) {
        String where="";
        if(from!=null){ where+=" AND created_at>=:from";p.addValue("from",LocalDateTime.ofInstant(from,ZoneOffset.UTC)); }
        if(to!=null){ where+=" AND created_at<:to";p.addValue("to",LocalDateTime.ofInstant(to,ZoneOffset.UTC)); }
        return where;
    }
    private Map<String,Object> detail(String value) throws SQLException {
        if(value==null)return null;
        try{return json.readValue(value,new TypeReference<>(){});}catch(Exception failure){throw new SQLException("Invalid stored audit detail",failure);}
    }
}
