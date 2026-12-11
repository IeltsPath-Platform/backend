package com.ieltspath.library.infrastructure.adapter;
import com.ieltspath.search.*;
import com.ieltspath.library.application.port.FlashcardImageStorage;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.*;
import java.util.*;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

@Testcontainers(disabledWithoutDocker=true)
class AdminVocabularySearchIntegrationTest {
    @Container static final PostgreSQLContainer<?> DB=new PostgreSQLContainer<>("postgres:15-alpine");
    static JdbcTemplate jdbc;static JdbcVocabularySearchReader reader;
    @BeforeAll static void setup(){var ds=new DriverManagerDataSource(DB.getJdbcUrl(),DB.getUsername(),DB.getPassword());Flyway.configure().dataSource(ds).locations("classpath:db/migration").load().migrate();jdbc=new JdbcTemplate(ds);var named=new NamedParameterJdbcTemplate(ds);var storage=mock(FlashcardImageStorage.class);var catalog=new VocabularyCatalogJdbcAdapter(named,storage,mock(VocabularyAudioUrlResolver.class));reader=new JdbcVocabularySearchReader(new JdbcCursorQuery(named,CursorCodec.fromSecret("test-only-strong-cursor-secret-0123456789","library")),named,catalog,storage);}
    @Test void itemMeaningFiltersApplyToSameSenseAndSetBeforeCursor(){
        UUID topic=topic("topic-query"),other=topic("topic-other"),set=set("Bộ kiểm thử",topic);
        UUID a=item("zzquerya"),b=item("zzqueryb"),c=item("zzqueryc");
        UUID sa=sense(a,topic,"B1","Ô nhiễm"),sb=sense(b,topic,"B1","Ô nhiễm"),sc=sense(c,other,"B1","Ô nhiễm");sense(c,topic,"C1","Khác");
        member(set,sa,0);member(set,sb,1);member(set,sc,2);
        var first=reader.items(q("o nhiem",1,null,"LEMMA_ASC"),"CONTENT_AUTHOR:a","vi","B1",topic,set,"ACTIVE");
        assertThat(first.totalElements()).isEqualTo(2);assertThat(first.content().getFirst().id()).isEqualTo(a);
        assertThat(reader.items(q("o nhiem",1,first.nextCursor(),"LEMMA_ASC"),"CONTENT_AUTHOR:a","vi","B1",topic,set,"ACTIVE").content().getFirst().id()).isEqualTo(b);
        assertThatThrownBy(()->reader.items(q("o nhiem",1,first.nextCursor(),"LEMMA_ASC"),"CONTENT_AUTHOR:a","vi","C1",topic,set,"ACTIVE")).isInstanceOf(InvalidSearchException.class);
    }
    @Test void topicSearchIsLiteralAndCountsAllMatches(){
        UUID a=topic("zz100%_\\"),b=topic("zz100axb");
        assertThat(reader.topics(q("%_\\",1,null,"NAME_ASC"),"CONTENT_AUTHOR:a",null).content()).extracting(row->row.id()).containsExactly(a);
        assertThat(reader.topics(q("zz100",1,null,"NAME_ASC"),"CONTENT_AUTHOR:a",null).totalElements()).isEqualTo(2);
    }
    @Test void setSearchFiltersAndWordsOnlyContainMembershipSenses(){
        UUID topic=topic("set-scoped-topic"),set=set("Bộ mục tiêu",topic),word=item("zzmembership");
        UUID in=sense(word,topic,"B2","trong bộ"),out=sense(word,topic,"B2","ngoài bộ");member(set,in,5);
        var sets=reader.sets(q("bo muc tieu",1,null,"NAME_ASC"),"CONTENT_AUTHOR:a","TOPIC",topic,"ACTIVE",null);
        assertThat(sets.content()).extracting(row->row.id()).containsExactly(set);assertThat(sets.content().getFirst().wordCount()).isEqualTo(1);
        var words=reader.items(q("",20,null,"SET_ORDER_ASC"),"CONTENT_AUTHOR:a","all",null,null,set,null);
        assertThat(words.content().getFirst().senses()).extracting(row->row.id()).containsExactly(in).doesNotContain(out);
    }
    @Test void adminSearchCanFindInactiveItemsWithoutChangingPublicHydration(){
        UUID item=item("zzinactive");jdbc.update("UPDATE vocabulary_items SET status='INACTIVE' WHERE id=?",item);
        assertThat(reader.items(q("zzinactive",20,null,"LEMMA_ASC"),"CONTENT_AUTHOR:a","en",null,null,null,"INACTIVE").content()).extracting(row->row.id()).containsExactly(item);
        assertThat(reader.items(q("zzinactive",20,null,"LEMMA_ASC"),"CONTENT_AUTHOR:a","en",null,null,null,"ACTIVE").content()).isEmpty();
    }
    @Test void activeSensePickerFiltersMatchingCountHydrationAndCursorScope(){
        UUID topic=topic("picker-topic"),word=item("zzpicker-a"),other=item("zzpicker-b"),inactiveOnly=item("zzpicker-c");
        UUID active=sense(word,topic,"B1","Hiện"),hidden=sense(word,topic,"B1","Ẩn riêng");sense(other,topic,"B1","Hiện");
        UUID hiddenOnly=sense(inactiveOnly,topic,"B1","Ẩn riêng");
        jdbc.update("UPDATE vocabulary_senses SET status='INACTIVE' WHERE id IN (?,?)",hidden,hiddenOnly);
        var page=reader.items(q("zzpicker",1,null,"LEMMA_ASC"),"CONTENT_AUTHOR:a","all",null,null,null,"ACTIVE","ACTIVE");
        assertThat(page.totalElements()).isEqualTo(2);assertThat(page.content().getFirst().id()).isEqualTo(word);
        assertThat(page.content().getFirst().senses()).extracting(row->row.id()).containsExactly(active);
        assertThat(page.content().getFirst().counts().definitions()).isEqualTo(1);
        assertThat(reader.items(q("an rieng",20,null,"LEMMA_ASC"),"CONTENT_AUTHOR:a","vi",null,null,null,"ACTIVE","ACTIVE").content()).isEmpty();
        assertThatThrownBy(()->reader.items(q("zzpicker",1,page.nextCursor(),"LEMMA_ASC"),"CONTENT_AUTHOR:a","all",null,null,null,"ACTIVE","INACTIVE")).isInstanceOf(InvalidSearchException.class);
    }
    private static UUID topic(String name){UUID id=UUID.randomUUID();jdbc.update("INSERT INTO vocabulary_topics(id,slug,name,name_vi) VALUES (?,?,?,?)",id,id.toString(),name,name);return id;}
    private static UUID set(String title,UUID topic){UUID id=UUID.randomUUID();jdbc.update("INSERT INTO vocabulary_sets(id,title,kind,topic_id) VALUES (?,?,'TOPIC',?)",id,title,topic);return id;}
    private static UUID item(String lemma){UUID id=UUID.randomUUID();jdbc.update("INSERT INTO vocabulary_items(id,lemma,normalized_lemma,status) VALUES (?,?,?,'ACTIVE')",id,lemma,lemma);return id;}
    private static UUID sense(UUID item,UUID topic,String cefr,String meaning){UUID id=UUID.randomUUID();jdbc.update("INSERT INTO vocabulary_senses(id,vocabulary_item_id,part_of_speech,vietnamese_meaning,example_sentence,status,topic_id,cefr_level) VALUES (?,?,'NOUN',?,'An example.','ACTIVE',?,?)",id,item,meaning,topic,cefr);return id;}
    @Test void partialReorderPreservesMembersOmittedFromLoadedPage(){
        UUID topic=topic("reorder-topic"),set=set("Reorder",topic);
        UUID a=sense(item("zzordera"),topic,"B1","a"),b=sense(item("zzorderb"),topic,"B1","b"),c=sense(item("zzorderc"),topic,"B1","c");
        member(set,a,0);member(set,b,1);member(set,c,2);
        var store=new JdbcVocabularySetOrderStore(new NamedParameterJdbcTemplate(jdbc));
        var transaction=new org.springframework.transaction.support.TransactionTemplate(new org.springframework.jdbc.datasource.DataSourceTransactionManager(jdbc.getDataSource()));
        transaction.executeWithoutResult(status->store.reorderVisible(set,List.of(c,a)));
        assertThat(jdbc.queryForList("SELECT sense_id FROM vocabulary_set_items WHERE set_id=? ORDER BY sort_order",UUID.class,set)).containsExactly(c,b,a);
        assertThatThrownBy(()->transaction.executeWithoutResult(status->store.reorderVisible(set,List.of(UUID.randomUUID())))).isInstanceOf(IllegalArgumentException.class);
        assertThat(jdbc.queryForObject("SELECT count(*) FROM vocabulary_set_items WHERE set_id=?",Long.class,set)).isEqualTo(3);
    }
    private static void member(UUID set,UUID sense,int order){jdbc.update("INSERT INTO vocabulary_set_items(set_id,sense_id,sort_order) VALUES (?,?,?)",set,sense,order);}
    private static SearchRequest q(String q,int size,String cursor,String sort){return new SearchRequest(q,size,cursor,true,sort);}
}
