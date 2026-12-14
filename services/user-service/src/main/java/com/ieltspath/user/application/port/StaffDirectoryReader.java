package com.ieltspath.user.application.port;

import java.util.List;
import java.util.UUID;

public interface StaffDirectoryReader {
    List<Entry> findByIds(List<UUID> ids);
    record Entry(UUID userId, String displayName, boolean deleted, long revision) {}
}
