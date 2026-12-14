package com.ieltspath.content.infrastructure.persistence.adapter;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.ieltspath.content.application.port.AdminContentSearchReader;
import com.ieltspath.search.InvalidSearchException;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Component;
import java.time.OffsetDateTime;
import java.util.*;

@Component
public class JdbcAdminContentSearchReader implements AdminContentSearchReader {
    private final NamedParameterJdbcTemplate jdbc;
    private final ObjectMapper json;
    public JdbcAdminContentSearchReader(NamedParameterJdbcTemplate jdbc, ObjectMapper json) {
        this.jdbc = jdbc;
        this.json = json;
    }
    @Override
    public Result search(Query query) {
        var sql = AdminContentSearchSql.build(query);
        String base = " FROM " + sql.from() + " WHERE " + sql.where();
        Long total = query.request().includeTotal()
                ? jdbc.queryForObject("SELECT COUNT(*)" + base, sql.params(), Long.class) : null;
        String after = "";
        if (!query.after().isEmpty()) {
            if (query.after().size() != 2) throw new InvalidSearchException("INVALID_CURSOR", "Mốc tải thêm không hợp lệ.");
            after = " AND (" + sql.key() + ", " + sql.id() + "::text) " + (sql.desc() ? "<" : ">")
                    + " (CAST(:lastKey AS " + sql.keyType() + "), :lastId)";
            sql.params().addValue("lastKey", query.after().getFirst()).addValue("lastId", query.after().getLast());
        }
        sql.params().addValue("limit", query.request().size() + 1);
        var rows = jdbc.query("SELECT (" + sql.payload() + ")::text AS payload, " + sql.key()
                        + " AS cursor_key, " + sql.id() + "::text AS cursor_id" + base + after
                        + " ORDER BY " + sql.key() + (sql.desc() ? " DESC" : " ASC") + ", " + sql.id()
                        + "::text" + (sql.desc() ? " DESC" : " ASC") + " LIMIT :limit", sql.params(),
                (rs, row) -> new Row(read(rs.getString("payload")), rs.getString("cursor_key"), rs.getString("cursor_id")));
        return new Result(rows, total);
    }
    @Override
    public Map<String, Map<String, Long>> summary(Query query) {
        Map<String, Map<String, Long>> result = new LinkedHashMap<>();
        List<String> facets = query.resource() == Resource.PACKAGES ? List.of("skill", "accessLevel", "status", "placementPool") : List.of("coverage");
        for (String facet : facets) {
            var filters = new TreeMap<>(query.filters());
            filters.remove(facet);
            var sql = AdminContentSearchSql.build(new Query(query.resource(), query.request(), filters, List.of()));
            String expression = sql.facets().get(facet);
            Map<String, Long> counts = new LinkedHashMap<>();
            jdbc.query("SELECT COALESCE(" + expression + ", 'OTHER') AS facet, COUNT(*) AS count FROM "
                    + sql.from() + " WHERE " + sql.where() + " GROUP BY " + expression, sql.params(),
                    rs -> { counts.put(rs.getString("facet"), rs.getLong("count")); });
            counts.put("ALL", counts.values().stream().mapToLong(Long::longValue).sum());
            result.put(facet, counts);
        }
        return result;
    }
    private Map<String, Object> read(String payload) {
        try {
            Map<String, Object> source = json.readValue(payload, new TypeReference<>() {});
            Map<String, Object> result = new LinkedHashMap<>();
            source.forEach((key, value) -> {
                StringBuilder camel = new StringBuilder();
                boolean upper = false;
                for (char c : key.toCharArray()) {
                    if (c == '_') upper = true;
                    else { camel.append(upper ? Character.toUpperCase(c) : c); upper = false; }
                }
                String name = camel.toString();
                Object normalized = Set.of("fromNode", "toNode").contains(name) ? normalize(value) : value;
                if (value instanceof String text && name.endsWith("At")) {
                    normalized = OffsetDateTime.parse(text).toInstant().toString();
                }
                result.put(name, normalized);
            });
            return result;
        } catch (java.io.IOException ex) { throw new IllegalStateException("Không thể đọc danh sách nội dung.", ex); }
    }
    private Object normalize(Object value) {
        if (value instanceof Map<?, ?> map) {
            try { return read(json.writeValueAsString(map)); }
            catch (java.io.IOException ex) { throw new IllegalStateException(ex); }
        }
        if (value instanceof List<?> list) return list.stream().map(this::normalize).toList();
        return value;
    }
}
