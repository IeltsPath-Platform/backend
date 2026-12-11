package com.ieltspath.search;

import org.junit.jupiter.api.Test;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;

class CursorPageTest {
    @Test void serializesNullContinuationAndOptionalTotalEvenWhenTheServiceOmitsNulls() throws Exception {
        var json = new com.fasterxml.jackson.databind.ObjectMapper()
                .setSerializationInclusion(com.fasterxml.jackson.annotation.JsonInclude.Include.NON_NULL);
        var tree = json.readTree(json.writeValueAsString(new CursorPage<>(List.of(), 20, false, null, null)));
        assertEquals(5, tree.size());
        assertTrue(tree.has("nextCursor"));
        assertTrue(tree.get("nextCursor").isNull());
        assertTrue(tree.has("totalElements"));
        assertTrue(tree.get("totalElements").isNull());
    }
    @Test void usesLastReturnedRowRatherThanTheExtraProbeRowForContinuation() {
        var page = CursorPage.from(List.of("a", "b", "c"), 2, 143L, key -> "after-" + key);
        assertEquals(List.of("a", "b"), page.content());
        assertTrue(page.hasMore());
        assertEquals("after-b", page.nextCursor());
        assertEquals(143L, page.totalElements());
    }

    @Test void fullFinalBatchDoesNotClaimMoreResults() {
        var page = CursorPage.from(List.of("a", "b"), 2, null, key -> fail("Must not encode a final cursor"));
        assertFalse(page.hasMore());
        assertNull(page.nextCursor());
        assertNull(page.totalElements());
    }

    @Test void emptyPageAndMappedPageKeepTheirMetadata() {
        var empty = CursorPage.from(List.<String>of(), 20, 0L, key -> fail());
        assertTrue(empty.content().isEmpty());
        assertFalse(empty.hasMore());
        var mapped = CursorPage.from(List.of("a", "bb"), 1, 2L, key -> "next").map(String::length);
        assertEquals(List.of(1), mapped.content());
        assertEquals("next", mapped.nextCursor());
        assertEquals(2L, mapped.totalElements());
    }

    @Test void refusesUnboundedBatchesAndInconsistentResponseMetadata() {
        assertThrows(IllegalArgumentException.class, () -> CursorPage.from(List.of(1, 2, 3), 1, null, Object::toString));
        assertThrows(IllegalArgumentException.class, () -> new CursorPage<>(List.of("a"), 20, true, null, null));
        assertThrows(IllegalArgumentException.class, () -> new CursorPage<>(List.of(), 20, true, "cursor", null));
    }
}
