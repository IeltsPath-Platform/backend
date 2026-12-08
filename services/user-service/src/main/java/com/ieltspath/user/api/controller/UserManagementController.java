package com.ieltspath.user.api.controller;

import com.ieltspath.commonsecurity.currentuser.CurrentUserProvider;
import com.ieltspath.user.api.dto.request.AdminResetPasswordRequest;
import com.ieltspath.user.api.dto.request.AssignRoleRequest;
import com.ieltspath.user.api.dto.request.ChangeUserStatusRequest;
import com.ieltspath.user.api.dto.request.CreateUserRequest;
import com.ieltspath.user.api.dto.response.LearnerProfileResponse;
import com.ieltspath.user.api.dto.response.OAuthIdentityResponse;
import com.ieltspath.user.api.dto.response.RoleResponse;
import com.ieltspath.user.api.dto.response.UserResponse;
import com.ieltspath.user.api.dto.response.UserPageResponse;
import com.ieltspath.user.application.command.AdminResetPasswordCommand;
import com.ieltspath.user.application.command.AssignRoleCommand;
import com.ieltspath.user.application.command.ChangeUserStatusCommand;
import com.ieltspath.user.application.command.CreateUserCommand;
import com.ieltspath.user.application.result.LearnerProfileResult;
import com.ieltspath.user.application.result.OAuthIdentityResult;
import com.ieltspath.user.application.result.UserStatsResult;
import com.ieltspath.user.application.usecase.AdminResetPasswordUseCase;
import com.ieltspath.user.application.usecase.AssignRoleUseCase;
import com.ieltspath.user.application.usecase.ChangeUserStatusUseCase;
import com.ieltspath.user.application.usecase.CreateUserUseCase;
import com.ieltspath.user.application.usecase.GetUserStatsUseCase;
import com.ieltspath.user.application.usecase.GetUsersPageUseCase;
import com.ieltspath.user.application.usecase.GetLearnerProfileUseCase;
import com.ieltspath.user.application.usecase.GetOAuthIdentitiesUseCase;
import com.ieltspath.user.application.usecase.GetUserByIdUseCase;
import com.ieltspath.user.domain.aggregate.Role;
import com.ieltspath.user.domain.aggregate.User;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

@RestController
@RequestMapping("/api/users")
@RequiredArgsConstructor
@PreAuthorize("hasRole('ADMIN')")
public class UserManagementController {

    private final GetUserStatsUseCase getUserStatsUseCase;
    private final GetUsersPageUseCase getUsersPageUseCase;
    private final CurrentUserProvider currentUserProvider;
    private final GetUserByIdUseCase getUserByIdUseCase;
    private final CreateUserUseCase createUserUseCase;
    private final AssignRoleUseCase assignRoleUseCase;
    private final ChangeUserStatusUseCase changeUserStatusUseCase;
    private final AdminResetPasswordUseCase adminResetPasswordUseCase;

    private final GetLearnerProfileUseCase getLearnerProfileUseCase;

    private final GetOAuthIdentitiesUseCase getOAuthIdentitiesUseCase;

    // --- User Management ---
    @GetMapping
    public UserPageResponse getUsers(@RequestParam(defaultValue = "0") int page,
                                     @RequestParam(defaultValue = "25") int size,
                                     @RequestParam(required = false) String role,
                                     @RequestParam(required = false) String status,
                                     @RequestParam(required = false) String search,
                                     @RequestParam(defaultValue = "false") boolean excludeSelf) {
        var result = getUsersPageUseCase.execute(page, size, role, status, search,
                excludeSelf ? currentUserProvider.requireUserId() : null);
        return new UserPageResponse(result.content().stream().map(this::toUserResponse).toList(), result.page(),
                result.size(), result.totalElements(), result.totalPages());
    }

    @GetMapping("/admin/stats")
    public UserStatsResult getUserStats() {
        return getUserStatsUseCase.execute();
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public UserResponse createUser(@Valid @RequestBody CreateUserRequest request) {
        return toUserResponse(createUserUseCase.execute(new CreateUserCommand(
                request.email(),
                request.password(),
                request.fullName(),
                request.phoneNumber(),
                request.roles(),
                currentUserProvider.requireUserId()
        )));
    }

    @GetMapping("/{id}")
    public UserResponse getUserById(@PathVariable("id") UUID id) {
        return toUserResponse(getUserByIdUseCase.execute(id));
    }

    @PutMapping("/{id}/roles")
    public UserResponse assignRoles(@PathVariable("id") UUID id, @Valid @RequestBody AssignRoleRequest request) {
        return toUserResponse(assignRoleUseCase.execute(new AssignRoleCommand(id, request.roles(), currentUserProvider.requireUserId())));
    }

    @PutMapping("/{id}/status")
    public UserResponse changeStatus(@PathVariable("id") UUID id, @Valid @RequestBody ChangeUserStatusRequest request) {
        return toUserResponse(changeUserStatusUseCase.execute(new ChangeUserStatusCommand(id, request.status(), request.lockReason(),
                currentUserProvider.requireUserId())));
    }

    @PutMapping("/{id}/password")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void resetPassword(@PathVariable("id") UUID id, @Valid @RequestBody AdminResetPasswordRequest request) {
        adminResetPasswordUseCase.execute(new AdminResetPasswordCommand(currentUserProvider.requireUserId(), id,
                request.newPassword()));
    }

    // --- Learner Profile Management ---
    @GetMapping("/{id}/profile")
    public LearnerProfileResponse getProfileById(@PathVariable("id") UUID id) {
        return toLearnerProfileResponse(getLearnerProfileUseCase.execute(id));
    }

    // --- OAuth Identity Management ---
    @GetMapping("/{id}/oauth")
    public List<OAuthIdentityResponse> getOAuthIdentitiesByUserId(@PathVariable("id") UUID id) {
        return getOAuthIdentitiesUseCase.execute(id).stream()
                .map(this::toOAuthIdentityResponse)
                .toList();
    }

    // --- Mapping Helpers ---
    private UserResponse toUserResponse(User user) {
        return new UserResponse(
                user.getId(),
                user.getEmail().value(),
                user.getFullName(),
                user.getPhoneNumber() == null ? null : user.getPhoneNumber().value(),
                user.getStatus().name(),
                toRoleResponses(user.getRoles()),
                user.getCreatedAt(),
                user.getUpdatedAt(),
                user.getPasswordHash() != null,
                user.isEmailVerified(),
                user.isRootAdmin()
        );
    }

    private Set<RoleResponse> toRoleResponses(Set<Role> roles) {
        return roles.stream()
                .map(role -> new RoleResponse(role.getId(), role.getName().name(), role.getDescription(), role.getCreatedAt(), role.getUpdatedAt()))
                .collect(Collectors.toSet());
    }

    private LearnerProfileResponse toLearnerProfileResponse(LearnerProfileResult result) {
        return new LearnerProfileResponse(
                result.userId(),
                result.displayName(),
                result.avatarReference(),
                result.bio(),
                result.selfReportedBand(),
                result.timezone(),
                result.visibility(),
                result.createdAt(),
                result.updatedAt()
        );
    }

    private OAuthIdentityResponse toOAuthIdentityResponse(OAuthIdentityResult result) {
        return new OAuthIdentityResponse(
                result.id(),
                result.userId(),
                result.provider(),
                result.providerSubject(),
                result.linkedAt(),
                result.lastAuthenticatedAt()
        );
    }
}
