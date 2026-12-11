package com.ieltspath.search;

import java.util.Set;

public record SearchRequest(String q, int size, String cursor, boolean includeTotal, String sort) {
    public SearchRequest {
        q = q == null ? "" : q.strip();
        cursor = cursor == null || cursor.isBlank() ? null : cursor;
        sort = sort == null ? "" : sort.strip();
        if (q.indexOf('\u0000') >= 0) {
            throw new InvalidSearchException("INVALID_QUERY", "Từ khóa chứa ký tự không hợp lệ.");
        }
        if (q.codePointCount(0, q.length()) > 100) {
            throw new InvalidSearchException("INVALID_QUERY", "Từ khóa tìm kiếm không được vượt quá 100 ký tự.");
        }
        if (size < 1 || size > 50) {
            throw new InvalidSearchException("INVALID_SIZE", "Số bản ghi mỗi lần tải phải từ 1 đến 50.");
        }
        if (cursor != null && cursor.length() > 8192) {
            throw new InvalidSearchException("INVALID_CURSOR", "Mốc tải thêm không hợp lệ. Vui lòng tải lại danh sách.");
        }
    }

    public SearchRequest withSort(String defaultSort, Set<String> allowed) {
        String selected = sort.isEmpty() ? defaultSort : sort;
        if (!allowed.contains(selected)) {
            throw new InvalidSearchException("INVALID_SORT", "Thứ tự sắp xếp không hợp lệ.");
        }
        return new SearchRequest(q, size, cursor, includeTotal, selected);
    }
}
