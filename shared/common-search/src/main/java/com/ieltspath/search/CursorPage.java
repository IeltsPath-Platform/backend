package com.ieltspath.search;

import com.fasterxml.jackson.annotation.JsonInclude;
import java.util.List;
import java.util.function.Function;

/** A bounded result; the continuation is derived from the last returned row, never an offset. */
@JsonInclude(JsonInclude.Include.ALWAYS)
public record CursorPage<T>(List<T> content, int size, boolean hasMore, String nextCursor, Long totalElements) {
    public CursorPage {
        content = List.copyOf(content);
        if (size < 1 || size > 50 || content.size() > size || hasMore != (nextCursor != null)
                || hasMore && content.isEmpty() || totalElements != null && totalElements < 0) {
            throw new IllegalArgumentException("Kết quả phân trang không hợp lệ.");
        }
    }

    public <R> CursorPage<R> map(Function<? super T, ? extends R> mapper) {
        List<R> mapped = content.stream().<R>map(mapper).toList();
        return new CursorPage<>(mapped, size, hasMore, nextCursor, totalElements);
    }

    public static <T> CursorPage<T> from(List<T> fetched, int size, Long total,
                                        Function<T, String> continuation) {
        if (size < 1 || size > 50 || fetched.size() > size + 1) {
            throw new IllegalArgumentException("Lô dữ liệu vượt quá giới hạn tải thêm.");
        }
        boolean more = fetched.size() > size;
        List<T> rows = List.copyOf(fetched.subList(0, Math.min(size, fetched.size())));
        return new CursorPage<>(rows, size, more, more ? continuation.apply(rows.getLast()) : null, total);
    }
}
