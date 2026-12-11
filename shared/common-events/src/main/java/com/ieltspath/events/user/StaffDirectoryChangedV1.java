package com.ieltspath.events.user;

import java.time.Instant;
import java.util.UUID;

/** Versioned staff identity; deleted identities carry no display name. */
public record StaffDirectoryChangedV1(UUID eventId, UUID userId, String displayName,
                                      boolean deleted, long revision, Instant occurredAt) {
    public static final String EVENT_TYPE = StaffDirectoryMessaging.CHANGED_ROUTING_KEY;
}
