package com.ieltspath.search;

import java.util.Collection;
import java.util.Map;
import java.util.TreeMap;

public final class SearchScope {
    private SearchScope() {}

    /** Length framing avoids collisions when filter values contain separators. */
    public static String of(String resource, String principal, SearchRequest request, Map<String, ?> filters) {
        StringBuilder result = new StringBuilder();
        append(result, resource);
        append(result, principal);
        append(result, SearchText.fold(request.q()));
        append(result, request.sort());
        new TreeMap<>(filters).forEach((key, value) -> {
            append(result, key);
            if (value instanceof Collection<?> values) {
                var ordered = values.stream().map(String::valueOf).sorted().toList();
                append(result, "list:" + ordered.size());
                ordered.forEach(item -> append(result, item));
            } else {
                append(result, value == null ? "null:" : "value:" + value);
            }
        });
        return result.toString();
    }

    private static void append(StringBuilder target, String value) {
        if (value == null) throw new IllegalArgumentException("Phạm vi tìm kiếm không hợp lệ.");
        target.append(value.length()).append(':').append(value);
    }
}
