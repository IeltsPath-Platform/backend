package com.ieltspath.access.infrastructure.persistence.adapter;

import com.ieltspath.search.*;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Component;
import java.util.*;

@Component
@RequiredArgsConstructor
public class JdbcCursorQuery {
    private final NamedParameterJdbcTemplate jdbc;
    private final CursorCodec codec;
    /** Expressions and SQL types are server constants, never request values. Last key must be unique. */
    public record Order(String expression, String type, boolean descending) {}
    private record Row<T>(T value, List<String> keys) {}
    public <T> CursorPage<T> page(String columns, String fromWhere, MapSqlParameterSource params,
                                  SearchRequest request, String scope, List<Order> order, RowMapper<T> mapper) {
        var keys = codec.decode(request.cursor(), scope);
        if (!keys.isEmpty() && keys.size() != order.size())
            throw new InvalidSearchException("INVALID_CURSOR", "Mốc tải thêm không hợp lệ. Vui lòng tải lại danh sách.");
        Long total = request.includeTotal() ? jdbc.queryForObject("SELECT count(*) " + fromWhere, params, Long.class) : null;
        StringBuilder select = new StringBuilder("SELECT ").append(columns);
        for (int i = 0; i < order.size(); i++) select.append(", ").append(order.get(i).expression()).append(" AS __cursor_").append(i);
        select.append(' ').append(fromWhere);
        if (!keys.isEmpty()) {
            List<String> branches = new ArrayList<>();
            for (int i = 0; i < order.size(); i++) {
                params.addValue("after" + i, keys.get(i));
                List<String> terms = new ArrayList<>();
                for (int j = 0; j <= i; j++) {
                    var key = order.get(j);
                    terms.add(key.expression() + (j < i ? " = " : key.descending() ? " < " : " > ")
                            + "CAST(:after" + j + " AS " + key.type() + ")");
                }
                branches.add("(" + String.join(" AND ", terms) + ")");
            }
            select.append(" AND (").append(String.join(" OR ", branches)).append(')');
        }
        select.append(" ORDER BY ").append(String.join(", ", order.stream()
                .map(o -> o.expression() + (o.descending() ? " DESC" : " ASC")).toList()));
        select.append(" LIMIT :cursorLimit");
        params.addValue("cursorLimit", request.size() + 1);
        List<Row<T>> rows = jdbc.query(select.toString(), params, (rs, n) -> {
            List<String> values = new ArrayList<>();
            for (int i = 0; i < order.size(); i++) values.add(rs.getString("__cursor_" + i));
            return new Row<>(mapper.mapRow(rs, n), values);
        });
        return CursorPage.from(rows, request.size(), total, row -> codec.encode(scope, row.keys())).map(Row::value);
    }
}

