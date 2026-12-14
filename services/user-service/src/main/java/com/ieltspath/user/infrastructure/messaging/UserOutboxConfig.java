package com.ieltspath.user.infrastructure.messaging;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.ieltspath.commonoutbox.AmqpOutboxPublisher;
import com.ieltspath.commonoutbox.JdbcOutboxStore;
import com.ieltspath.commonoutbox.OutboxPublisher;
import com.ieltspath.commonoutbox.OutboxRecord;
import com.ieltspath.commonoutbox.OutboxStore;
import com.ieltspath.events.user.EmailVerificationRequestedV1;
import com.ieltspath.events.user.GoogleAccountLinkedV1;
import com.ieltspath.events.user.GoogleAccountUnlinkedV1;
import com.ieltspath.events.user.PasswordChangedV1;
import com.ieltspath.events.user.PasswordResetGoogleOnlyV1;
import com.ieltspath.events.user.PasswordResetRequestedV1;
import com.ieltspath.events.user.UserDeletedV1;
import com.ieltspath.events.user.UserEmailVerificationStateV1;
import com.ieltspath.events.user.UserMessaging;
import com.ieltspath.events.user.UserSessionsRevokedV1;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.core.JdbcTemplate;

import java.io.IOException;
import java.time.Duration;
import java.time.Instant;
import java.util.Set;

/**
 * What user-service tells the shared outbox relay: its table, where each event type goes, and the lifetime of a link.
 * The table's payload holds the raw token of a reset or verification link, so it is erased once the broker has the event.
 */
@Configuration
class UserOutboxConfig {
    private static final Set<String> SUPPORTED_EVENT_TYPES = Set.of(
            PasswordResetRequestedV1.EVENT_TYPE, PasswordChangedV1.EVENT_TYPE, GoogleAccountLinkedV1.EVENT_TYPE,
            GoogleAccountUnlinkedV1.EVENT_TYPE, PasswordResetGoogleOnlyV1.EVENT_TYPE, EmailVerificationRequestedV1.EVENT_TYPE,
            UserEmailVerificationStateV1.EVENT_TYPE, UserDeletedV1.EVENT_TYPE, UserSessionsRevokedV1.EVENT_TYPE,
            com.ieltspath.events.user.StaffDirectoryChangedV1.EVENT_TYPE);

    @Bean
    OutboxStore userOutboxStore(JdbcTemplate jdbc) {
        return new JdbcOutboxStore(jdbc, "outbox_events",
                JdbcOutboxStore.Options.none().clearingPayloadWhenPublished().syncingStatus());
    }

    @Bean
    OutboxPublisher userOutboxPublisher(RabbitTemplate rabbitTemplate, ObjectMapper mapper,
                                        @Value("${app.outbox.relay.confirm-timeout:PT5S}") Duration confirmTimeout) {
        return new AmqpOutboxPublisher(rabbitTemplate,
                event -> SUPPORTED_EVENT_TYPES.contains(event.eventType())
                        ? new AmqpOutboxPublisher.Route(UserMessaging.EXCHANGE, event.eventType(), event.eventType())
                        : null,
                confirmTimeout,
                (builder, event) -> {
                    // Only a link with a token expires (reset, verification); the other notices stay valid until delivered.
                    Instant linkExpiresAt = linkExpiry(mapper, event);
                    if (linkExpiresAt != null) {
                        builder.setExpiration(Long.toString(Math.max(0, Duration.between(Instant.now(), linkExpiresAt).toMillis())));
                    }
                });
    }

    private static Instant linkExpiry(ObjectMapper mapper, OutboxRecord event) {
        try {
            if (PasswordResetRequestedV1.EVENT_TYPE.equals(event.eventType())) {
                return mapper.readValue(event.payload(), PasswordResetRequestedV1.class).expiresAt();
            }
            if (EmailVerificationRequestedV1.EVENT_TYPE.equals(event.eventType())) {
                return mapper.readValue(event.payload(), EmailVerificationRequestedV1.class).expiresAt();
            }
            return null;
        } catch (IOException unreadable) {
            throw new IllegalStateException("The link event could not be read", unreadable);
        }
    }
}
