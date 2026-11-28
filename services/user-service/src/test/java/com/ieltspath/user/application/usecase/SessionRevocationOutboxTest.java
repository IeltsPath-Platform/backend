package com.ieltspath.user.application.usecase;

import com.ieltspath.events.user.UserSessionsRevokedV1;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Arrays;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

@ExtendWith(MockitoExtension.class)
class SessionRevocationOutboxTest {
    @Mock UserNoticeOutbox outbox;

    private UserSessionsRevokedV1 written(UUID userId) {
        ArgumentCaptor<UUID> eventId = ArgumentCaptor.forClass(UUID.class);
        ArgumentCaptor<Object> event = ArgumentCaptor.forClass(Object.class);
        verify(outbox).enqueue(eventId.capture(), eq(userId), eq(UserSessionsRevokedV1.EVENT_TYPE), event.capture());
        UserSessionsRevokedV1 revoked = (UserSessionsRevokedV1) event.getValue();
        assertThat(revoked.eventId()).isEqualTo(eventId.getValue());
        assertThat(revoked.eventType()).isEqualTo(UserSessionsRevokedV1.EVENT_TYPE);
        assertThat(revoked.userId()).isEqualTo(userId);
        assertThat(revoked.occurredAt()).isNotNull();
        return revoked;
    }

    @Test
    void namedSessionsAreSentOnceEach() {
        UUID userId = UUID.randomUUID();
        UUID session = UUID.randomUUID();

        new SessionRevocationOutbox(outbox).sessions(userId, Arrays.asList(session, null, session), "LOGOUT");

        UserSessionsRevokedV1 event = written(userId);
        assertThat(event.allSessions()).isFalse();
        assertThat(event.sessionIds()).containsExactly(session);
        assertThat(event.exceptSessionId()).isNull();
        assertThat(event.reason()).isEqualTo("LOGOUT");
    }

    @Test
    void noSessionMeansNoEvent() {
        new SessionRevocationOutbox(outbox).sessions(UUID.randomUUID(), List.of(), "LOGOUT");

        verifyNoInteractions(outbox);
    }

    @Test
    void allSessionsCarriesNoListAndNoKeptSession() {
        UUID userId = UUID.randomUUID();

        new SessionRevocationOutbox(outbox).allSessions(userId, "PASSWORD_CHANGE");

        UserSessionsRevokedV1 event = written(userId);
        assertThat(event.allSessions()).isTrue();
        assertThat(event.sessionIds()).isEmpty();
        assertThat(event.exceptSessionId()).isNull();
    }

    @Test
    void allSessionsExceptOneNamesTheKeptSession() {
        UUID userId = UUID.randomUUID();
        UUID kept = UUID.randomUUID();

        new SessionRevocationOutbox(outbox).allSessionsExcept(userId, kept, "USER_REQUEST");

        UserSessionsRevokedV1 event = written(userId);
        assertThat(event.allSessions()).isTrue();
        assertThat(event.exceptSessionId()).isEqualTo(kept);
    }

    @Test
    void allSessionsExceptNeedsTheKeptSession() {
        assertThatThrownBy(() -> new SessionRevocationOutbox(outbox).allSessionsExcept(UUID.randomUUID(), null, "X"))
                .isInstanceOf(NullPointerException.class);
        verifyNoInteractions(outbox);
    }
}
