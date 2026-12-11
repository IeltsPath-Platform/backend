package com.ieltspath.search;

import org.junit.jupiter.api.Test;
import java.util.Set;
import static org.junit.jupiter.api.Assertions.*;

class SearchRequestTest {
    @Test void validatesLimitsWithoutSilentlyClamping() {
        assertThrows(InvalidSearchException.class, () -> new SearchRequest("a".repeat(101), 20, null, false, ""));
        assertThrows(InvalidSearchException.class, () -> new SearchRequest("", 0, null, false, ""));
        assertThrows(InvalidSearchException.class, () -> new SearchRequest("", 51, null, false, ""));
        assertThrows(InvalidSearchException.class, () -> new SearchRequest("a\u0000b", 20, null, false, ""));
        assertEquals("", new SearchRequest(null, 20, null, false, null).q());
    }

    @Test void selectsOnlyAnAllowedSort() {
        var request = new SearchRequest(" ARTICLE ", 20, null, true, "").withSort("CODE_ASC", Set.of("CODE_ASC", "CODE_DESC"));
        assertEquals("CODE_ASC", request.sort());
        assertEquals("ARTICLE", request.q());
        assertThrows(InvalidSearchException.class, () -> new SearchRequest("", 20, null, false, "code;DROP TABLE users").withSort("CODE_ASC", Set.of("CODE_ASC")));
    }

    @Test void foldsVietnameseAndTreatsSqlWildcardsAsLiteralCharacters() {
        assertEquals("diem ngu phap", SearchText.fold(" Điểm Ngữ Pháp "));
        assertEquals("%100\\%\\_\\\\d%", SearchText.contains("100%_\\Đ"));
        assertEquals("%a%", SearchText.contains("a"));
    }
}
