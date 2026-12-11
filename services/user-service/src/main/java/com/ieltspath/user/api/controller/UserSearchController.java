package com.ieltspath.user.api.controller;

import com.ieltspath.commonsecurity.currentuser.CurrentUserProvider;
import com.ieltspath.search.*;
import com.ieltspath.user.application.usecase.SearchUsersUseCase;
import com.ieltspath.user.api.dto.response.*;
import com.ieltspath.user.domain.aggregate.User;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import java.time.Instant;
import java.util.UUID;
import java.util.stream.Collectors;

@RestController
@RequiredArgsConstructor
public class UserSearchController {
    private final SearchUsersUseCase search;
    private final CurrentUserProvider currentUser;
    public record Query(String q, Integer size, String cursor, Boolean includeTotal, String sort) {
        SearchRequest request() { return new SearchRequest(q,size==null?20:size,cursor,Boolean.TRUE.equals(includeTotal),sort); }
    }
    @GetMapping("/api/users/admin/users/search")
    @PreAuthorize("hasRole('ADMIN')")
    public CursorPage<UserResponse> users(@ModelAttribute Query query, @RequestParam(required=false) String role,
            @RequestParam(required=false) String status, @RequestParam(defaultValue="false") boolean excludeSelf) {
        return search.users(query.request(),"ADMIN:"+currentUser.requireUserId(),role,status,
                excludeSelf?currentUser.requireUserId():null).map(UserSearchController::user);
    }
    @GetMapping("/api/users/learners/search")
    @PreAuthorize("hasRole('STAFF_MANAGER')")
    public CursorPage<LearnerDirectoryResponse.Learner> learners(@ModelAttribute Query query,
            @RequestParam(required=false) String status) {
        return search.users(query.request(),"STAFF_MANAGER:"+currentUser.requireUserId(),"CUSTOMER",status,null)
                .map(u -> new LearnerDirectoryResponse.Learner(u.getId(),u.getEmail().value(),u.getFullName(),u.getStatus().name()));
    }
    @GetMapping("/api/users/admin/users/{id}/auth-events/search")
    @PreAuthorize("hasRole('ADMIN')")
    public CursorPage<AuthAuditEventResponse> events(@PathVariable UUID id,@ModelAttribute Query query,
            @RequestParam(required=false) String eventType,@RequestParam(required=false) Instant from,@RequestParam(required=false) Instant to) {
        return search.events(query.request(),"ADMIN:"+currentUser.requireUserId(),id,eventType,from,to).map(AuthAuditEventResponse::from);
    }
    @GetMapping("/api/users/admin/users/{id}/login-history/search")
    @PreAuthorize("hasRole('ADMIN')")
    public CursorPage<LoginHistoryResponse> logins(@PathVariable UUID id,@ModelAttribute Query query,
            @RequestParam(required=false) Boolean success,@RequestParam(required=false) Instant from,@RequestParam(required=false) Instant to) {
        return search.logins(query.request(),"ADMIN:"+currentUser.requireUserId(),id,success,from,to).map(LoginHistoryResponse::from);
    }
    @GetMapping("/internal/users/sales-staff/search")
    @PreAuthorize("hasRole('STAFF_MANAGER')")
    public CursorPage<SalesStaffResponse> sales(@ModelAttribute Query query,@RequestParam(required=false) Boolean active) {
        return search.sales(query.request(),"STAFF_MANAGER:"+currentUser.requireUserId(),active).map(SalesStaffResponse::from);
    }
    private static UserResponse user(User u) {
        return new UserResponse(u.getId(),u.getEmail().value(),u.getFullName(),u.getPhoneNumber()==null?null:u.getPhoneNumber().value(),
                u.getStatus().name(),u.getRoles().stream().map(r -> new RoleResponse(r.getId(),r.getName().name(),r.getDescription(),r.getCreatedAt(),r.getUpdatedAt())).collect(Collectors.toSet()),
                u.getCreatedAt(),u.getUpdatedAt(),u.getPasswordHash()!=null,u.isEmailVerified(),u.isRootAdmin());
    }
    public record SalesLookup(java.util.List<UUID> ids) {}
    @PostMapping("/internal/users/sales-staff/lookup")
    @PreAuthorize("hasRole('STAFF_MANAGER')")
    public java.util.List<SalesStaffResponse> salesLookup(@RequestBody SalesLookup request) {
        return search.salesByIds(request.ids()).stream().map(SalesStaffResponse::from).toList();
    }
}
