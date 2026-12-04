package com.ieltspath.user.api.controller;

import com.ieltspath.user.support.UserFixtures;
import com.ieltspath.commonsecurity.config.CommonSecurityAutoConfiguration;
import com.ieltspath.user.application.command.AdminResetPasswordCommand;
import com.ieltspath.user.application.command.AssignRoleCommand;
import com.ieltspath.user.application.command.ChangeUserStatusCommand;
import com.ieltspath.user.application.command.CreateUserCommand;
import com.ieltspath.user.application.command.UpdateLearnerProfileCommand;
import com.ieltspath.user.application.command.UpdateUserCommand;
import com.ieltspath.user.application.result.AccountActionTokenResult;
import com.ieltspath.user.application.result.LearnerProfileResult;
import com.ieltspath.user.application.result.OAuthIdentityResult;
import com.ieltspath.user.application.usecase.AdminResetPasswordUseCase;
import com.ieltspath.user.application.usecase.AssignRoleUseCase;
import com.ieltspath.user.application.usecase.ChangeUserStatusUseCase;
import com.ieltspath.user.application.usecase.CreateUserUseCase;
import com.ieltspath.user.application.usecase.DeleteLearnerProfileUseCase;
import com.ieltspath.user.application.usecase.DeleteUserUseCase;
import com.ieltspath.user.application.usecase.GetActionTokensByUserIdUseCase;
import com.ieltspath.user.application.usecase.GetAllUsersUseCase;
import com.ieltspath.user.application.usecase.GetUsersPageUseCase;
import com.ieltspath.user.domain.result.UserPage;
import com.ieltspath.user.application.usecase.GetLearnerProfileUseCase;
import com.ieltspath.user.application.usecase.GetOAuthIdentitiesUseCase;
import com.ieltspath.user.application.usecase.GetUserByIdUseCase;
import com.ieltspath.user.application.usecase.RevokeUserActionTokensUseCase;
import com.ieltspath.user.application.usecase.UnlinkOAuthIdentityUseCase;
import com.ieltspath.user.application.usecase.UpdateLearnerProfileUseCase;
import com.ieltspath.user.application.usecase.UpdateUserUseCase;
import com.ieltspath.user.domain.aggregate.User;
import com.ieltspath.user.domain.exception.UserManagementRuleViolationException;
import com.ieltspath.user.domain.vo.Email;
import com.ieltspath.user.domain.vo.UserStatus;
import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.OctetSequenceKey;
import com.nimbusds.jose.jwk.source.ImmutableJWKSet;
import com.nimbusds.jose.proc.SecurityContext;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.ImportAutoConfiguration;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;

import javax.crypto.spec.SecretKeySpec;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Base64;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(UserManagementController.class)
@ImportAutoConfiguration(CommonSecurityAutoConfiguration.class)
@TestPropertySource(properties = {
    "app.auth.external-jwt-issuer=urn:code-base:auth",
    "app.auth.internal-jwt-issuer=urn:code-base:api-gateway",
    "spring.cloud.config.enabled=false"
})
class UserManagementControllerSecurityTest {

    private static final String INTERNAL_SECRET = "ZmVkY2JhOTg3NjU0MzIxMGZlZGNiYTk4NzY1NDMyMTA=";
    private static final String INTERNAL_ISSUER = "urn:code-base:api-gateway";

    @Autowired
    private MockMvc mockMvc;

    @MockBean
    private GetAllUsersUseCase getAllUsersUseCase;

    @MockBean
    private GetUsersPageUseCase getUsersPageUseCase;
    @MockBean
    private GetUserByIdUseCase getUserByIdUseCase;
    @MockBean
    private CreateUserUseCase createUserUseCase;
    @MockBean
    private UpdateUserUseCase updateUserUseCase;
    @MockBean
    private AssignRoleUseCase assignRoleUseCase;
    @MockBean
    private ChangeUserStatusUseCase changeUserStatusUseCase;
    @MockBean
    private DeleteUserUseCase deleteUserUseCase;
    @MockBean
    private AdminResetPasswordUseCase adminResetPasswordUseCase;

    @MockBean
    private GetLearnerProfileUseCase getLearnerProfileUseCase;
    @MockBean
    private UpdateLearnerProfileUseCase updateLearnerProfileUseCase;
    @MockBean
    private DeleteLearnerProfileUseCase deleteLearnerProfileUseCase;

    @MockBean
    private GetOAuthIdentitiesUseCase getOAuthIdentitiesUseCase;
    @MockBean
    private UnlinkOAuthIdentityUseCase unlinkOAuthIdentityUseCase;

    @MockBean
    private GetActionTokensByUserIdUseCase getActionTokensByUserIdUseCase;
    @MockBean
    private RevokeUserActionTokensUseCase revokeUserActionTokensUseCase;

    @DynamicPropertySource
    static void hmacProperties(DynamicPropertyRegistry registry) {
        registry.add("app.auth.internal-jwt-secret", () -> INTERNAL_SECRET);
    }

    @Test
    void unauthenticatedRequestIsUnauthorized() throws Exception {
        mockMvc.perform(get("/api/users"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void customerCannotAccessAnyAdminEndpoint() throws Exception {
        UUID userId = UUID.randomUUID();
        String customerToken = signedToken(INTERNAL_SECRET, userId, INTERNAL_ISSUER, List.of("CUSTOMER"));

        mockMvc.perform(get("/api/users")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + customerToken))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/api/users/{id}", userId)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + customerToken))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/api/users/{id}/profile", userId)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + customerToken))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/api/users/{id}/oauth", userId)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + customerToken))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/api/users/{id}/action-tokens", userId)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + customerToken))
                .andExpect(status().isForbidden());
    }

    @Test
    void onlyAnAdministratorResetsAPasswordAndTheActorComesFromTheToken() throws Exception {
        UUID adminId = UUID.randomUUID();
        UUID userId = UUID.randomUUID();
        String body = "{\"newPassword\":\"Moi-Matkhau-2026\"}";

        mockMvc.perform(put("/api/users/{id}/password", userId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer "
                                + signedToken(INTERNAL_SECRET, userId, INTERNAL_ISSUER, List.of("CUSTOMER")))
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isForbidden());
        org.mockito.Mockito.verifyNoInteractions(adminResetPasswordUseCase);

        String adminToken = "Bearer " + signedToken(INTERNAL_SECRET, adminId, INTERNAL_ISSUER, List.of("ADMIN"));
        mockMvc.perform(put("/api/users/{id}/password", userId).header(HttpHeaders.AUTHORIZATION, adminToken)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"newPassword\":\"\"}"))
                .andExpect(status().isBadRequest());
        mockMvc.perform(put("/api/users/{id}/password", userId).header(HttpHeaders.AUTHORIZATION, adminToken)
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isNoContent());

        verify(adminResetPasswordUseCase).execute(new AdminResetPasswordCommand(adminId, userId, "Moi-Matkhau-2026"));
    }

    @Test
    void adminCanListUsers() throws Exception {
        when(getUsersPageUseCase.execute(0, 25, null, null, null)).thenReturn(new UserPage(List.of(), 0, 25, 0));
        String adminToken = signedToken(INTERNAL_SECRET, UUID.randomUUID(), INTERNAL_ISSUER, List.of("ADMIN"));

        mockMvc.perform(get("/api/users")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content").isArray())
                .andExpect(jsonPath("$.page").value(0))
                .andExpect(jsonPath("$.size").value(25))
                .andExpect(jsonPath("$.totalElements").value(0))
                .andExpect(jsonPath("$.totalPages").value(0));

        mockMvc.perform(get("/api/users/admin/all")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isOk());
    }

    @Test
    void passesUserListFiltersAndPageParametersToTheUseCase() throws Exception {
        when(getUsersPageUseCase.execute(1, 20, "ADMIN", "LOCKED", "minh"))
                .thenReturn(new UserPage(List.of(), 1, 20, 0));
        String adminToken = signedToken(INTERNAL_SECRET, UUID.randomUUID(), INTERNAL_ISSUER, List.of("ADMIN"));

        mockMvc.perform(get("/api/users?page=1&size=20&role=ADMIN&status=LOCKED&search=minh")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.page").value(1))
                .andExpect(jsonPath("$.size").value(20));

        verify(getUsersPageUseCase).execute(1, 20, "ADMIN", "LOCKED", "minh");
    }

    @Test
    void adminCanCreateUser() throws Exception {
        UUID newUserId = UUID.randomUUID();
        when(createUserUseCase.execute(any(CreateUserCommand.class))).thenReturn(user(newUserId));
        String adminToken = signedToken(INTERNAL_SECRET, UUID.randomUUID(), INTERNAL_ISSUER, List.of("ADMIN"));

        String body = """
                {
                    "email": "newuser@example.com",
                    "password": "Password123!",
                    "fullName": "New User",
                    "phoneNumber": "0987654321",
                    "roles": ["CUSTOMER"]
                }
                """;

        mockMvc.perform(post("/api/users")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content(body))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(newUserId.toString()));
    }

    @Test
    void adminCanGetUserById() throws Exception {
        UUID targetId = UUID.randomUUID();
        when(getUserByIdUseCase.execute(targetId)).thenReturn(user(targetId));
        String adminToken = signedToken(INTERNAL_SECRET, UUID.randomUUID(), INTERNAL_ISSUER, List.of("ADMIN"));

        mockMvc.perform(get("/api/users/{id}", targetId)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(targetId.toString()));
    }

    @Test
    void adminCanUpdateUser() throws Exception {
        UUID targetId = UUID.randomUUID();
        when(updateUserUseCase.execute(any(UpdateUserCommand.class))).thenReturn(user(targetId));
        String adminToken = signedToken(INTERNAL_SECRET, UUID.randomUUID(), INTERNAL_ISSUER, List.of("ADMIN"));

        String body = """
                {
                    "fullName": "Updated Admin User",
                    "phoneNumber": "0987654321"
                }
                """;

        mockMvc.perform(put("/api/users/{id}", targetId)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content(body))
                .andExpect(status().isOk());
    }

    @Test
    void adminCanAssignRoles() throws Exception {
        UUID targetId = UUID.randomUUID();
        when(assignRoleUseCase.execute(any(AssignRoleCommand.class))).thenReturn(user(targetId));
        String adminToken = signedToken(INTERNAL_SECRET, UUID.randomUUID(), INTERNAL_ISSUER, List.of("ADMIN"));

        String body = """
                {
                    "roles": ["CUSTOMER", "EXAMINER"]
                }
                """;

        mockMvc.perform(put("/api/users/{id}/roles", targetId)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content(body))
                .andExpect(status().isOk());
    }

    @Test
    void roleConflictReturnsUnprocessableEntityAndCode() throws Exception {
        UUID adminId = UUID.randomUUID();
        when(createUserUseCase.execute(any(CreateUserCommand.class)))
                .thenThrow(new UserManagementRuleViolationException("ROLE_CONFLICT", "ADMIN cannot be combined with EXAMINER"));
        String adminToken = signedToken(INTERNAL_SECRET, adminId, INTERNAL_ISSUER, List.of("ADMIN"));

        mockMvc.perform(post("/api/users")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"email":"new@example.com","password":"secret123","fullName":"New User","roles":["ADMIN","EXAMINER"]}
                        """))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.details.code").value("ROLE_CONFLICT"));
    }

    @Test
    void selfAdminRemovalReturnsConflictAndCode() throws Exception {
        UUID adminId = UUID.randomUUID();
        when(assignRoleUseCase.execute(any(AssignRoleCommand.class)))
                .thenThrow(new UserManagementRuleViolationException("SELF_ADMIN_REMOVAL", "An administrator cannot remove their own ADMIN role"));
        String adminToken = signedToken(INTERNAL_SECRET, adminId, INTERNAL_ISSUER, List.of("ADMIN"));

        mockMvc.perform(put("/api/users/{id}/roles", adminId)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"roles\":[\"CUSTOMER\"]}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.details.code").value("SELF_ADMIN_REMOVAL"));
    }

    @Test
    void adminCanChangeUserStatus() throws Exception {
        UUID targetId = UUID.randomUUID();
        when(changeUserStatusUseCase.execute(any(ChangeUserStatusCommand.class))).thenReturn(user(targetId));
        String adminToken = signedToken(INTERNAL_SECRET, UUID.randomUUID(), INTERNAL_ISSUER, List.of("ADMIN"));

        String body = """
                {
                    "status": "LOCKED"
                }
                """;

        mockMvc.perform(put("/api/users/{id}/status", targetId)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content(body))
                .andExpect(status().isOk());
    }

    @Test
    void adminCanDeleteUser() throws Exception {
        UUID targetId = UUID.randomUUID();
        when(deleteUserUseCase.execute(eq(targetId), any(UUID.class))).thenReturn(user(targetId));
        String adminToken = signedToken(INTERNAL_SECRET, UUID.randomUUID(), INTERNAL_ISSUER, List.of("ADMIN"));

        mockMvc.perform(delete("/api/users/{id}", targetId)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isOk());
    }

    @Test
    void adminCanManageLearnerProfile() throws Exception {
        UUID targetId = UUID.randomUUID();
        when(getLearnerProfileUseCase.execute(targetId)).thenReturn(profileResult(targetId, "Target Learner"));
        when(updateLearnerProfileUseCase.execute(any(UpdateLearnerProfileCommand.class)))
                .thenReturn(profileResult(targetId, "Admin Updated"));
        String adminToken = signedToken(INTERNAL_SECRET, UUID.randomUUID(), INTERNAL_ISSUER, List.of("ADMIN"));

        mockMvc.perform(get("/api/users/{id}/profile", targetId)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.displayName").value("Target Learner"));

        String body = """
                {
                    "displayName": "Admin Updated",
                    "visibility": "PUBLIC"
                }
                """;

        mockMvc.perform(put("/api/users/{id}/profile", targetId)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content(body))
                .andExpect(status().isOk());

        mockMvc.perform(delete("/api/users/{id}/profile", targetId)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.message").value("Xóa hồ sơ học tập thành công"));

        verify(deleteLearnerProfileUseCase).execute(targetId);
    }

    @Test
    void adminCanManageOAuthIdentities() throws Exception {
        UUID targetId = UUID.randomUUID();
        when(getOAuthIdentitiesUseCase.execute(targetId)).thenReturn(List.of());
        String adminToken = signedToken(INTERNAL_SECRET, UUID.randomUUID(), INTERNAL_ISSUER, List.of("ADMIN"));

        mockMvc.perform(get("/api/users/{id}/oauth", targetId)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isOk());

        mockMvc.perform(delete("/api/users/{id}/oauth/{provider}", targetId, "GOOGLE")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.message").value("Hủy liên kết tài khoản OAuth của người dùng thành công"));

        verify(unlinkOAuthIdentityUseCase).execute(targetId, "GOOGLE");
    }

    @Test
    void adminCanManageActionTokens() throws Exception {
        UUID targetId = UUID.randomUUID();
        when(getActionTokensByUserIdUseCase.execute(targetId)).thenReturn(List.of(
                new AccountActionTokenResult(UUID.randomUUID(), targetId, "PASSWORD_RESET",
                        LocalDateTime.now().plusMinutes(15), null, LocalDateTime.now())
        ));
        String adminToken = signedToken(INTERNAL_SECRET, UUID.randomUUID(), INTERNAL_ISSUER, List.of("ADMIN"));

        mockMvc.perform(get("/api/users/{id}/action-tokens", targetId)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].purpose").value("PASSWORD_RESET"));

        mockMvc.perform(delete("/api/users/{id}/action-tokens", targetId)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.message").value("Thu hồi toàn bộ token của người dùng thành công"));

        verify(revokeUserActionTokensUseCase).execute(targetId);
    }

    private User user(UUID id) {
        return UserFixtures.user()
                .id(id)
                .email(new Email("user@example.com"))
                .fullName("User Name")
                .status(UserStatus.ACTIVE)
                .roles(Set.of())
                .build();
    }

    private LearnerProfileResult profileResult(UUID userId, String displayName) {
        return new LearnerProfileResult(
                userId,
                displayName,
                null,
                "Bio",
                BigDecimal.valueOf(7.0),
                "Asia/Ho_Chi_Minh",
                "PUBLIC",
                LocalDateTime.now(),
                LocalDateTime.now()
        );
    }

    private String signedToken(String secret, UUID subject, String issuer, List<String> roles) {
        Instant now = Instant.now();
        JwtClaimsSet claims = JwtClaimsSet.builder()
                .issuer(issuer)
                .subject(subject.toString())
                .expiresAt(now.plusSeconds(300))
                .claim("roles", roles)
                .build();
        return jwtEncoder(secret).encode(JwtEncoderParameters.from(
                JwsHeader.with(MacAlgorithm.HS256).build(), claims)).getTokenValue();
    }

    private static JwtEncoder jwtEncoder(String secret) {
        OctetSequenceKey key = new OctetSequenceKey.Builder(
                new SecretKeySpec(Base64.getDecoder().decode(secret), "HmacSHA256"))
                .build();
        return new org.springframework.security.oauth2.jwt.NimbusJwtEncoder(
                new ImmutableJWKSet<SecurityContext>(new JWKSet(key)));
    }
}
