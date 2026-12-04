package com.ieltspath.user.api.controller;

import com.ieltspath.user.support.UserFixtures;
import com.ieltspath.commonsecurity.config.CommonSecurityAutoConfiguration;
import com.ieltspath.user.application.command.UpdateUserCommand;
import com.ieltspath.user.application.usecase.DeleteMyAccountUseCase;
import com.ieltspath.user.application.usecase.GetMyProfileUseCase;
import com.ieltspath.user.application.usecase.RegisterUseCase;
import com.ieltspath.user.application.command.RegisterCommand;
import com.ieltspath.user.domain.exception.WeakPasswordException;
import com.ieltspath.user.application.usecase.UpdateUserUseCase;
import com.ieltspath.user.domain.aggregate.User;
import com.ieltspath.user.domain.vo.Email;
import com.ieltspath.user.domain.vo.PhoneNumber;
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
import java.time.Instant;
import java.util.Base64;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(UserController.class)
@ImportAutoConfiguration(CommonSecurityAutoConfiguration.class)
@TestPropertySource(properties = {
    "app.auth.external-jwt-issuer=urn:code-base:auth",
    "app.auth.internal-jwt-issuer=urn:code-base:api-gateway",
    "app.security.public-endpoints[0].method=POST",
    "app.security.public-endpoints[0].patterns[0]=/api/users/register",
    "spring.cloud.config.enabled=false"
})
class UserControllerSecurityTest {

    private static final String EXTERNAL_SECRET = "MDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODlhYmNkZWY=";
    private static final String INTERNAL_SECRET = "ZmVkY2JhOTg3NjU0MzIxMGZlZGNiYTk4NzY1NDMyMTA=";
    private static final String EXTERNAL_ISSUER = "urn:code-base:auth";
    private static final String INTERNAL_ISSUER = "urn:code-base:api-gateway";

    @Autowired
    private MockMvc mockMvc;

    @MockBean
    private RegisterUseCase registerUseCase;
    @MockBean
    private GetMyProfileUseCase getMyProfileUseCase;
    @MockBean
    private UpdateUserUseCase updateUserUseCase;
    @MockBean
    private DeleteMyAccountUseCase deleteMyAccountUseCase;

    @DynamicPropertySource
    static void hmacProperties(DynamicPropertyRegistry registry) {
        registry.add("app.auth.external-jwt-secret", () -> EXTERNAL_SECRET);
        registry.add("app.auth.internal-jwt-secret", () -> INTERNAL_SECRET);
    }

    @Test
    void spoofedUserHeadersDoNotAuthenticateProtectedEndpoints() throws Exception {
        mockMvc.perform(get("/api/users/me")
                .header("X-User-Id", UUID.randomUUID().toString())
                .header("X-User-Roles", "ADMIN"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void getMeUsesCurrentUserFromInternalToken() throws Exception {
        UUID userId = UUID.randomUUID();
        when(getMyProfileUseCase.execute(userId)).thenReturn(user(userId));

        mockMvc.perform(get("/api/users/me")
                .header(HttpHeaders.AUTHORIZATION,
                        "Bearer " + signedToken(INTERNAL_SECRET, userId,
                                INTERNAL_ISSUER, List.of("CUSTOMER"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(userId.toString()));

        verify(getMyProfileUseCase).execute(userId);
    }

    @Test
    void updateMeUsesCurrentUserFromInternalToken() throws Exception {
        UUID userId = UUID.randomUUID();
        when(updateUserUseCase.execute(any(UpdateUserCommand.class))).thenReturn(user(userId));

        String body = """
                {
                    "fullName": "Updated Self",
                    "phoneNumber": "0987654321"
                }
                """;

        mockMvc.perform(put("/api/users/me")
                .header(HttpHeaders.AUTHORIZATION,
                        "Bearer " + signedToken(INTERNAL_SECRET, userId,
                                INTERNAL_ISSUER, List.of("CUSTOMER")))
                .contentType(MediaType.APPLICATION_JSON)
                .content(body))
                .andExpect(status().isOk());

        verify(updateUserUseCase).execute(any(UpdateUserCommand.class));
    }

    @Test
    void internalTokenWithWrongIssuerIsRejected() throws Exception {
        UUID subject = UUID.randomUUID();

        mockMvc.perform(get("/api/users/me")
                .header(HttpHeaders.AUTHORIZATION,
                        "Bearer " + signedToken(INTERNAL_SECRET, subject,
                                "other-issuer", List.of("CUSTOMER"))))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void externalAccessTokenIsRejectedByUserService() throws Exception {
        mockMvc.perform(get("/api/users/me")
                .header(HttpHeaders.AUTHORIZATION,
                        "Bearer " + signedToken(EXTERNAL_SECRET, UUID.randomUUID(),
                                EXTERNAL_ISSUER, List.of("CUSTOMER"))))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void internalTokenWithoutSubjectIsRejected() throws Exception {
        mockMvc.perform(get("/api/users/me")
                .header(HttpHeaders.AUTHORIZATION,
                        "Bearer " + signedTokenWithoutSubject(INTERNAL_SECRET,
                                INTERNAL_ISSUER, List.of("CUSTOMER"))))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void internalTokenWithNonUuidSubjectIsRejected() throws Exception {
        mockMvc.perform(get("/api/users/me")
                .header(HttpHeaders.AUTHORIZATION,
                        "Bearer " + signedToken(INTERNAL_SECRET, "not-a-uuid",
                                INTERNAL_ISSUER, List.of("CUSTOMER"))))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void internalTokenWithUnsupportedRoleIsRejected() throws Exception {
        mockMvc.perform(get("/api/users/me")
                .header(HttpHeaders.AUTHORIZATION,
                        "Bearer " + signedToken(INTERNAL_SECRET, UUID.randomUUID().toString(),
                                INTERNAL_ISSUER, List.of("SUPER_ADMIN"))))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void configuredPublicRegisterEndpointDoesNotRequireBearerToken() throws Exception {
        mockMvc.perform(post("/api/users/register")
                .contentType("application/json")
                .content("{}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void registerWithAPasswordOver72BytesReturnsTheVietnameseMessage() throws Exception {
        String body = """
                {"email":"learner@example.com","password":"%s","fullName":"Learner","phoneNumber":"0123 456 789"}
                """.formatted("ậ".repeat(25));

        mockMvc.perform(post("/api/users/register")
                .contentType("application/json")
                .content(body))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.details.password")
                        .value("Mật khẩu phải có từ 8 đến 72 ký tự (chữ có dấu tính nhiều byte hơn)"));
    }

    @Test
    void registerRejectsACommonPasswordWithTheStableErrorCode() throws Exception {
        doThrow(new WeakPasswordException(List.of("TOO_COMMON")))
                .when(registerUseCase).execute(any(RegisterCommand.class));
        mockMvc.perform(post("/api/users/register")
                        .contentType("application/json")
                        .content("{\"email\":\"common-password@example.com\",\"password\":\"password\",\"fullName\":\"Learner\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Mật khẩu chưa đủ mạnh."))
                .andExpect(jsonPath("$.code").value("WEAK_PASSWORD"))
                .andExpect(jsonPath("$.details.reasons").value("TOO_COMMON"));
    }

    @Test
    void registerWithALetterPhoneNumberReturnsTheVietnameseMessage() throws Exception {
        String body = """
                {"email":"learner@example.com","password":"secret123","fullName":"Learner","phoneNumber":"abc"}
                """;

        mockMvc.perform(post("/api/users/register")
                .contentType("application/json")
                .content(body))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.details.phoneNumber").value("Số điện thoại không hợp lệ"));
    }

    private String signedToken(
            String secret,
            UUID subject,
            String issuer,
            List<String> roles
    ) {
        return signedToken(secret, subject.toString(), issuer, roles);
    }

    private String signedToken(
            String secret,
            String subject,
            String issuer,
            List<String> roles
    ) {
        Instant now = Instant.now();
        JwtClaimsSet claims = JwtClaimsSet.builder()
                .issuer(issuer)
                .subject(subject)
                .expiresAt(now.plusSeconds(300))
                .claim("roles", roles)
                .build();
        return jwtEncoder(secret).encode(JwtEncoderParameters.from(
                JwsHeader.with(MacAlgorithm.HS256).build(), claims)).getTokenValue();
    }

    private String signedTokenWithoutSubject(
            String secret,
            String issuer,
            List<String> roles
    ) {
        Instant now = Instant.now();
        JwtClaimsSet claims = JwtClaimsSet.builder()
                .issuer(issuer)
                .expiresAt(now.plusSeconds(300))
                .claim("roles", roles)
                .build();
        return jwtEncoder(secret).encode(JwtEncoderParameters.from(
                JwsHeader.with(MacAlgorithm.HS256).build(), claims)).getTokenValue();
    }

    private User user(UUID id) {
        return UserFixtures.user()
                .id(id)
                .email(new Email("owner@example.com"))
                .fullName("Owner")
                .phoneNumber(new PhoneNumber("0912345678"))
                .status(UserStatus.ACTIVE)
                .roles(Set.of())
                .build();
    }

    private static JwtEncoder jwtEncoder(String secret) {
        OctetSequenceKey key = new OctetSequenceKey.Builder(
                new SecretKeySpec(Base64.getDecoder().decode(secret), "HmacSHA256"))
                .build();
        return new org.springframework.security.oauth2.jwt.NimbusJwtEncoder(
                new ImmutableJWKSet<SecurityContext>(new JWKSet(key)));
    }
}
