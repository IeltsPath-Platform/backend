package com.ieltspath.search;

import org.junit.jupiter.api.Test;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import static org.junit.jupiter.api.Assertions.*;

class CursorCodecTest {
    private static final String SECRET = "test-only-admin-search-secret-at-least-32-bytes";
    private static final Clock CLOCK = Clock.fixed(Instant.parse("2026-12-11T00:00:00Z"), ZoneOffset.UTC);
    private final CursorCodec codec = CursorCodec.fromSecret(SECRET, "content", CLOCK, Duration.ofMinutes(30));
    private final SearchRequest request = new SearchRequest("mạo từ", 20, null, true, "CODE_ASC");

    @Test void preservesTypedBoundaryRepresentationsAndUnicodeWithoutDependingOnWallClock() {
        List<String> keys = List.of("áo:100%_", "2026-12-10T03:05:00.123456Z", "06e98f25-c21a-49d4-9177-d5544ee420d6");
        assertEquals(keys, codec.decode(codec.encode("scope", keys), "scope"));
        assertEquals(List.of(), codec.decode(null, "scope"));
    }

    @Test void rejectsAlteredPayloadAndSignature() {
        String token = codec.encode("scope", List.of("ARTICLE", "uuid"));
        String[] parts = token.split("\\.");
        byte[] bytes = Base64.getUrlDecoder().decode(parts[0]);
        bytes[4] ^= 1;
        String tampered = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes) + "." + parts[1];
        assertEquals("INVALID_CURSOR", assertThrows(InvalidSearchException.class, () -> codec.decode(tampered, "scope")).code());
        assertThrows(InvalidSearchException.class, () -> codec.decode(parts[0] + ".AAAA", "scope"));
    }

    @Test void expiresAtTheExactBoundary() {
        String token = codec.encode("scope", List.of("key"));
        CursorCodec later = CursorCodec.fromSecret(SECRET, "content", Clock.offset(CLOCK, Duration.ofMinutes(30)), Duration.ofMinutes(30));
        assertEquals("CURSOR_EXPIRED", assertThrows(InvalidSearchException.class, () -> later.decode(token, "scope")).code());
    }

    @Test void bindsContinuationToResourceUserFiltersAndOrder() {
        String scope = SearchScope.of("errors", "author-a", request, Map.of("status", "ACTIVE", "inactiveAllowed", true));
        String token = codec.encode(scope, List.of("ARTICLE", "uuid"));
        List<String> otherScopes = List.of(
                SearchScope.of("questions", "author-a", request, Map.of("status", "ACTIVE", "inactiveAllowed", true)),
                SearchScope.of("errors", "author-b", request, Map.of("status", "ACTIVE", "inactiveAllowed", true)),
                SearchScope.of("errors", "author-a", request, Map.of("status", "INACTIVE", "inactiveAllowed", true)),
                SearchScope.of("errors", "author-a", request, Map.of("status", "ACTIVE", "inactiveAllowed", false)),
                SearchScope.of("errors", "author-a", new SearchRequest("khác", 20, null, true, "CODE_ASC"), Map.of("status", "ACTIVE", "inactiveAllowed", true)),
                SearchScope.of("errors", "author-a", new SearchRequest("mạo từ", 20, null, true, "CODE_DESC"), Map.of("status", "ACTIVE", "inactiveAllowed", true)));
        for (String other : otherScopes) assertThrows(InvalidSearchException.class, () -> codec.decode(token, other));
    }

    @Test void canonicalizesEquivalentFiltersButPreservesListBoundaries() {
        String a = SearchScope.of("r", "u", request, Map.of("types", List.of("A", "B")));
        String b = SearchScope.of("r", "u", request, Map.of("types", List.of("B", "A")));
        String joined = SearchScope.of("r", "u", request, Map.of("types", List.of("A, B")));
        assertEquals(a, b);
        assertNotEquals(a, joined);
        var next = new SearchRequest("MAO TU", 50, "unused", false, "CODE_ASC");
        assertEquals(a, SearchScope.of("r", "u", next, Map.of("types", List.of("A", "B"))));
    }

    @Test void acceptsTokensAcrossInstancesButNotAcrossServicesOrSecrets() {
        String token = codec.encode("scope", List.of("a"));
        assertEquals(List.of("a"), CursorCodec.fromSecret(SECRET, "content", CLOCK, Duration.ofMinutes(30)).decode(token, "scope"));
        assertThrows(InvalidSearchException.class, () -> CursorCodec.fromSecret(SECRET, "user", CLOCK, Duration.ofMinutes(30)).decode(token, "scope"));
        assertThrows(InvalidSearchException.class, () -> CursorCodec.fromSecret(SECRET + "new", "content", CLOCK, Duration.ofMinutes(30)).decode(token, "scope"));
    }

    @Test void rejectsMalformedOrOversizedTokensWithoutExposingTheirContents() {
        for (String token : List.of(".", "a.b.c", "%%%.$$$", "A".repeat(8193))) {
            var failure = assertThrows(InvalidSearchException.class, () -> codec.decode(token, "scope"));
            assertEquals("Mốc tải thêm không hợp lệ. Vui lòng tải lại danh sách.", failure.getMessage());
        }
    }

    @Test void requiresAStrongConfiguredSecretAndNonemptyKeys() {
        assertThrows(IllegalArgumentException.class, () -> CursorCodec.fromSecret("short", "content"));
        assertThrows(IllegalArgumentException.class, () -> codec.encode("scope", List.of()));
    }
}
