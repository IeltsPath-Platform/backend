package com.ieltspath.library.infrastructure.adapter;
import com.ieltspath.library.application.port.VocabularySetOrderStore;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;
import java.util.*;

@Repository @RequiredArgsConstructor
public class JdbcVocabularySetOrderStore implements VocabularySetOrderStore {
    private final NamedParameterJdbcTemplate jdbc;
    @Override @Transactional
    public void reorderVisible(UUID setId,List<UUID> ids){
        if(jdbc.queryForList("SELECT id FROM vocabulary_sets WHERE id=:id FOR UPDATE",Map.of("id",setId),UUID.class).isEmpty())
            throw new IllegalArgumentException("Không tìm thấy bộ từ vựng.");
        var p=Map.of("set",setId,"ids",ids);
        Long count=jdbc.queryForObject("SELECT count(*) FROM vocabulary_set_items WHERE set_id=:set AND sense_id IN (:ids)",p,Long.class);
        if(count==null||count!=ids.size())throw new IllegalArgumentException("Danh sách từ trong bộ đã thay đổi. Vui lòng tải lại.");
        // Normalize ranks in SQL to remove legacy ties, without reading the whole set into memory.
        jdbc.update("WITH ranked AS (SELECT sense_id,row_number() OVER(ORDER BY sort_order,sense_id)-1 AS rank FROM vocabulary_set_items WHERE set_id=:set) "
                +"UPDATE vocabulary_set_items si SET sort_order=r.rank FROM ranked r WHERE si.set_id=:set AND si.sense_id=r.sense_id",p);
        var positions=jdbc.queryForList("SELECT sort_order FROM vocabulary_set_items WHERE set_id=:set AND sense_id IN (:ids) ORDER BY sort_order",p,Integer.class);
        for(int i=0;i<ids.size();i++)jdbc.update("UPDATE vocabulary_set_items SET sort_order=:position WHERE set_id=:set AND sense_id=:sense",Map.of("position",positions.get(i),"set",setId,"sense",ids.get(i)));
        jdbc.update("UPDATE vocabulary_sets SET updated_at=now() WHERE id=:set",p);
    }
}
