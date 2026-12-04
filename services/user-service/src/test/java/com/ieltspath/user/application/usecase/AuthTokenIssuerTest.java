package com.ieltspath.user.application.usecase;

import com.ieltspath.user.support.UserFixtures;
import com.ieltspath.user.application.command.LoginContext;
import com.ieltspath.user.application.port.AuthAuditContextProvider;
import com.ieltspath.user.config.AuthTokenProperties;
import com.ieltspath.user.domain.aggregate.RefreshToken;
import com.ieltspath.user.domain.aggregate.User;
import com.ieltspath.user.domain.repository.RefreshTokenRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** A new sign-in session records the device and address of the request, which the session list shows. */
class AuthTokenIssuerTest {
    private final com.ieltspath.user.application.port.AccessTokenIssuer jwt =
            mock(com.ieltspath.user.application.port.AccessTokenIssuer.class);
    private final RefreshTokenRepository tokens = mock(RefreshTokenRepository.class);
    private final TokenHashService hashes = mock(TokenHashService.class);
    private final AuthTokenProperties properties = mock(AuthTokenProperties.class);
    private final AuthAuditContextProvider context = mock(AuthAuditContextProvider.class);
    private final AuthTokenIssuer issuer = new AuthTokenIssuer(jwt, tokens, hashes, properties, context);
    private final User user = UserFixtures.user().id(UUID.randomUUID()).build();

    @BeforeEach
    void stubCollaborators() {
        when(jwt.createAccessToken(any(), any())).thenReturn("access-token");
        when(hashes.hash(anyString())).thenReturn("hashed");
        when(properties.refreshTokenMaxAgeSeconds()).thenReturn(3600L);
        when(tokens.save(any())).thenAnswer(invocation -> invocation.getArgument(0));
    }

    @Test
    void newSessionStoresTheAddressAndDeviceOfTheSignInRequest() {
        when(context.current()).thenReturn(new LoginContext("203.113.152.10", "Mozilla/5.0 (Android 14)"));

        issuer.issue(user);

        RefreshToken stored = savedToken();
        assertThat(stored.getIpAddress()).isEqualTo("203.113.152.10");
        assertThat(stored.getUserAgent()).isEqualTo("Mozilla/5.0 (Android 14)");
    }

    @Test
    void newSessionOutsideARequestStoresNoAddress() {
        when(context.current()).thenReturn(null);

        issuer.issue(user);

        RefreshToken stored = savedToken();
        assertThat(stored.getIpAddress()).isNull();
        assertThat(stored.getUserAgent()).isNull();
    }

    private RefreshToken savedToken() {
        ArgumentCaptor<RefreshToken> captor = ArgumentCaptor.forClass(RefreshToken.class);
        verify(tokens).save(captor.capture());
        return captor.getValue();
    }
}
