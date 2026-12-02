package com.ieltspath.commonsecurity.revocation;

import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;

class RevocationKeysTest {
    @Test
    void namesTheKeyOfASessionAndOfAnAccount() {
        UUID id = UUID.fromString("00000000-0000-0000-0000-000000000001");

        assertEquals("auth:revoked:sid:00000000-0000-0000-0000-000000000001", RevocationKeys.session(id));
        assertEquals("auth:revoked:user:00000000-0000-0000-0000-000000000001", RevocationKeys.user(id));
    }

    @Test
    void buildsTheSameKeyFromTheTextOfAClaimAsFromTheId() {
        UUID id = UUID.randomUUID();

        assertEquals(RevocationKeys.session(id), RevocationKeys.session(id.toString()));
        assertEquals(RevocationKeys.user(id), RevocationKeys.user(id.toString()));
    }
}
