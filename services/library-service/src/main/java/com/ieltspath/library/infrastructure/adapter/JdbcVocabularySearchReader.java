package com.ieltspath.library.infrastructure.adapter;
import com.ieltspath.search.*;
import com.ieltspath.library.application.port.*;
import com.ieltspath.library.application.result.*;
import com.ieltspath.library.domain.vo.*;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.namedparam.*;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;
import java.sql.*;
import java.time.Instant;
import java.util.*;
import java.util.function.Function;
import java.util.stream.Collectors;

@Repository @RequiredArgsConstructor @Transactional(readOnly=true, isolation=org.springframework.transaction.annotation.Isolation.REPEATABLE_READ)
public class JdbcVocabularySearchReader implements VocabularySearchReader {
    private final JdbcCursorQuery pages;
    private final NamedParameterJdbcTemplate jdbc;
    private final VocabularyCatalogJdbcAdapter catalog;
    private final FlashcardImageStorage storage;
    @Override public CursorPage<CatalogItemResult> items(SearchRequest q,String principal,String lang,String cefr,UUID topic,UUID set,String status,String senseStatus){
        var p=params(q);String where="FROM vocabulary_items i WHERE 1=1";
        if(status!=null){where+=" AND i.status=:status";p.addValue("status",status);}
        String senses="FROM vocabulary_senses s WHERE s.vocabulary_item_id=i.id";
        if(senseStatus!=null){senses+=" AND s.status=:senseStatus";p.addValue("senseStatus",senseStatus);}
        if(cefr!=null){senses+=" AND s.cefr_level=:cefr";p.addValue("cefr",cefr);}
        if(topic!=null){senses+=" AND s.topic_id=:topic";p.addValue("topic",topic);}
        if(set!=null){senses+=" AND EXISTS(SELECT 1 FROM vocabulary_set_items si WHERE si.sense_id=s.id AND si.set_id=:set)";p.addValue("set",set);}
        if(cefr!=null||topic!=null||set!=null||senseStatus!=null)where+=" AND EXISTS(SELECT 1 "+senses+")";
        if(!q.q().isEmpty()){
            String lemma="search_fold(i.lemma) LIKE :q ESCAPE '\\'";
            String meaning="EXISTS(SELECT 1 "+senses+" AND (search_fold(s.vietnamese_meaning) LIKE :q ESCAPE '\\'"+(lang.equals("all")?" OR search_fold(s.english_definition) LIKE :q ESCAPE '\\'":"")+"))";
            where+=" AND ("+(lang.equals("en")?lemma:lang.equals("vi")?meaning:lemma+" OR "+meaning)+")";
        }
        var filters=new HashMap<String,Object>(p.getValues());filters.put("lang",lang);
        String field=q.sort().startsWith("CREATED")?"i.created_at":q.sort().equals("SET_ORDER_ASC")?
                "(SELECT min(si.sort_order) FROM vocabulary_set_items si JOIN vocabulary_senses s ON s.id=si.sense_id WHERE si.set_id=:set AND s.vocabulary_item_id=i.id)":"search_fold(i.lemma) COLLATE \"C\"";
        String type=q.sort().startsWith("CREATED")?"timestamptz":q.sort().equals("SET_ORDER_ASC")?"integer":"text";
        var page=pages.page("i.id",where,p,q,SearchScope.of("vocabulary-items",principal,q,filters),order(field,type,"i.id",q),(r,n)->r.getObject("id",UUID.class));
        if(page.content().isEmpty())return page.map(id->(CatalogItemResult)null);
        var found=catalog.loadAdminItems(page.content()).stream().collect(Collectors.toMap(CatalogItemResult::id,Function.identity()));
        if(senseStatus!=null)found.replaceAll((id,item)->withSenses(item,item.senses().stream().filter(s->s.status().name().equals(senseStatus)).toList()));
        if(set!=null){
            var members=jdbc.queryForList("SELECT si.sense_id FROM vocabulary_set_items si JOIN vocabulary_senses s ON s.id=si.sense_id WHERE si.set_id=:set AND s.vocabulary_item_id IN (:ids) ORDER BY si.sort_order,si.sense_id",Map.of("set",set,"ids",page.content()),UUID.class);
            var ranks=new HashMap<UUID,Integer>();for(int index=0;index<members.size();index++)ranks.put(members.get(index),index);
            found.replaceAll((id,item)->withSenses(item,item.senses().stream().filter(s->ranks.containsKey(s.id())).sorted(Comparator.comparingInt(s->ranks.get(s.id()))).toList()));
        }
        return page.map(found::get);
    }
    @Override public CursorPage<VocabularyTopicResult> topics(SearchRequest q,String principal,String status){
        var p=params(q);String where="FROM vocabulary_topics t WHERE 1=1";
        if(status!=null){where+=" AND t.status=:status";p.addValue("status",status);}
        if(!q.q().isEmpty())where+=" AND (search_fold(t.slug) LIKE :q ESCAPE '\\' OR search_fold(t.name) LIKE :q ESCAPE '\\' OR search_fold(t.name_vi) LIKE :q ESCAPE '\\')";
        String field=q.sort().equals("ORDER_ASC")?"t.sort_order":"search_fold(t."+(q.sort().startsWith("CODE")?"slug":"name")+") COLLATE \"C\"";
        return pages.page("t.*,(SELECT count(*) FROM vocabulary_senses s WHERE s.topic_id=t.id) AS word_count",where,p,q,SearchScope.of("vocabulary-topics",principal,q,p.getValues()),
                order(field,q.sort().equals("ORDER_ASC")?"integer":"text","t.id",q),this::topic);
    }
    @Override public CursorPage<VocabularySetResult> sets(SearchRequest q,String principal,String kind,UUID topic,String status,String cefr){
        var p=params(q);String where="FROM vocabulary_sets s LEFT JOIN vocabulary_topics t ON t.id=s.topic_id WHERE 1=1";
        if(kind!=null){where+=" AND s.kind=:kind";p.addValue("kind",kind);}
        if(topic!=null){where+=" AND (s.topic_id=:topic OR EXISTS(SELECT 1 FROM vocabulary_set_items si JOIN vocabulary_senses vs ON vs.id=si.sense_id WHERE si.set_id=s.id AND vs.topic_id=:topic))";p.addValue("topic",topic);}
        if(status!=null){where+=" AND s.status=:status";p.addValue("status",status);}
        if(cefr!=null){where+=" AND s.cefr_level=:cefr";p.addValue("cefr",cefr);}
        if(!q.q().isEmpty())where+=" AND (search_fold(s.title) LIKE :q ESCAPE '\\' OR s.id::text LIKE :q ESCAPE '\\')";
        return pages.page("s.*,t.name AS topic_name,t.name_vi AS topic_name_vi,(SELECT count(*) FROM vocabulary_set_items si WHERE si.set_id=s.id) AS word_count",where,p,q,
                SearchScope.of("vocabulary-sets",principal,q,p.getValues()),order(q.sort().equals("ORDER_ASC")?"s.sort_order":"search_fold(s.title) COLLATE \"C\"",q.sort().equals("ORDER_ASC")?"integer":"text","s.id",q),this::set);
    }
    @Override public List<VocabularyTopicResult> topicsByIds(List<UUID> ids){
        return jdbc.query("SELECT t.*,(SELECT count(*) FROM vocabulary_senses s WHERE s.topic_id=t.id) AS word_count FROM vocabulary_topics t WHERE t.id IN (:ids)",Map.of("ids",ids),this::topic);
    }
    @Override public List<CatalogItemResult> itemsByIds(List<UUID> ids){return catalog.loadAdminItems(ids);}
    private VocabularyTopicResult topic(ResultSet r,int n)throws SQLException{
        return new VocabularyTopicResult(r.getObject("id",UUID.class),r.getString("slug"),r.getString("name"),r.getString("name_vi"),r.getString("cover_key"),storage.publicUrl(r.getString("cover_key")),r.getInt("sort_order"),r.getLong("word_count"),ContentStatus.valueOf(r.getString("status")),instant(r,"created_at"),instant(r,"updated_at"));
    }
    private VocabularySetResult set(ResultSet r,int n)throws SQLException{
        String level=r.getString("cefr_level");CefrLevel cefr=level==null?null:CefrLevel.valueOf(level);
        return new VocabularySetResult(r.getObject("id",UUID.class),r.getString("title"),r.getString("description"),VocabularySetKind.valueOf(r.getString("kind")),cefr,r.getObject("topic_id",UUID.class),r.getString("topic_name"),r.getString("topic_name_vi"),r.getString("cover_key"),storage.publicUrl(r.getString("cover_key")),r.getInt("sort_order"),ContentStatus.valueOf(r.getString("status")),cefr==null?null:cefr.bandRange(),null,r.getLong("word_count"),null,instant(r,"created_at"),instant(r,"updated_at"));
    }
    private static CatalogItemResult withSenses(CatalogItemResult i,List<CatalogSenseResult> senses){
        var counts=new CatalogCountsResult(senses.size(),senses.stream().mapToInt(s->s.collocations().size()).sum(),senses.stream().mapToInt(s->s.synonyms().size()+s.antonyms().size()).sum(),senses.stream().mapToInt(s->s.commonMistakes().size()).sum(),senses.stream().mapToInt(s->s.examples().size()).sum());
        return new CatalogItemResult(i.id(),i.lemma(),i.normalizedLemma(),i.ipa(),i.pronunciationAudioReference(),i.ipaUk(),i.ipaUs(),i.audioUkReference(),i.audioUsReference(),i.frequencyRank(),i.academicWordList(),i.wordFamily(),i.status(),i.createdAt(),i.updatedAt(),senses,counts);
    }
    private static List<JdbcCursorQuery.Order> order(String field,String type,String id,SearchRequest q){return List.of(new JdbcCursorQuery.Order(field,type,q.sort().endsWith("DESC")),new JdbcCursorQuery.Order(id,"uuid",q.sort().endsWith("DESC")));}
    private static MapSqlParameterSource params(SearchRequest q){return new MapSqlParameterSource("q",SearchText.contains(q.q()));}
    private static Instant instant(ResultSet r,String field)throws SQLException{var v=r.getTimestamp(field);return v==null?null:v.toInstant();}
}
