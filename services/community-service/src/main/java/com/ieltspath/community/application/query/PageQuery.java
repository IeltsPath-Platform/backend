package com.ieltspath.community.application.query;

import com.ieltspath.community.domain.exception.CommunityException;

public record PageQuery(int page, int size) {
    public PageQuery {
        if (page < 0) {
            throw new CommunityException("Số trang không được âm");
        }
        if (size < 1 || size > 100) {
            throw new CommunityException("Mỗi trang chỉ được lấy từ 1 đến 100 mục");
        }
    }
}
