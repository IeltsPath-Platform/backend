---
phase: 6
title: "Kiểm thử đầu cuối và tài liệu"
status: pending
priority: P2
dependencies: [4, 5]
---

# Phase 6: Kiểm thử đầu cuối và tài liệu

## Overview

Chạy cả luồng trên Docker/local, đối chiếu quyền và quảng cáo Premium.

## Implementation Steps

1. Kịch bản: Premium gửi → giám khảo A nhận, nghe, chấm → học viên xem.
2. Kịch bản lỗi: không Premium; giám khảo đầy; trễ hạn → đổi; hủy; giám khảo B truy cập URL ghi âm.
3. Kiểm `PricingCards` và `PremiumPlansDialog` ("giáo viên chấm Writing/Speaking không giới hạn") khớp quyết định A1.
4. Đối chiếu contract với hành vi thật.
5. PR riêng cho backend và frontend; merge/triển khai backend trước.

## Success Criteria

- [ ] Hai kịch bản đạt, ghi kết quả vào `reports/`.
- [ ] `mvn -B -ntp verify` và `docker compose config --quiet` xanh.
- [ ] Tài liệu không còn câu "Speaking chưa có giáo viên chấm".

## Risk Assessment

- Frontend mới + backend cũ: nút giáo viên sẽ lỗi → thứ tự triển khai backend trước.
