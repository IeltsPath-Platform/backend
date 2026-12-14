package com.ieltspath.user.application.usecase;

import com.ieltspath.user.application.port.StaffDirectoryReader;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import java.util.List;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class LookupStaffDirectoryUseCase {
    private final StaffDirectoryReader reader;
    public List<StaffDirectoryReader.Entry> execute(List<UUID> ids) {
        if (ids == null || ids.isEmpty() || ids.size() > 50 || ids.stream().anyMatch(java.util.Objects::isNull))
            throw new IllegalArgumentException("Vui lòng chọn từ 1 đến 50 giám khảo hợp lệ.");
        return reader.findByIds(ids.stream().distinct().toList());
    }
}
