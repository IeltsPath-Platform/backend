package com.ieltspath.user.infrastructure.adapter;

import com.ieltspath.user.application.port.StaffDirectoryReader;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

@Repository
@RequiredArgsConstructor
public class JdbcStaffDirectoryReader implements StaffDirectoryReader {
    private final NamedParameterJdbcTemplate jdbc;
    @Override public List<Entry> findByIds(List<UUID> ids) {
        if (ids.isEmpty()) return List.of();
        if (ids.size() > 50) throw new IllegalArgumentException("Chỉ được tra cứu tối đa 50 giám khảo.");
        var found = jdbc.query("SELECT user_id, display_name, deleted, revision FROM staff_directory WHERE user_id IN (:ids)",
                Map.of("ids", ids), (row, n) -> new Entry(row.getObject(1, UUID.class), row.getString(2), row.getBoolean(3), row.getLong(4)))
                .stream().collect(Collectors.toMap(Entry::userId, Function.identity()));
        return ids.stream().map(id -> found.getOrDefault(id, new Entry(id, null, true, 0))).toList();
    }
}
