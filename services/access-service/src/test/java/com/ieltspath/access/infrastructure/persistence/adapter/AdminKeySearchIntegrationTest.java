package com.ieltspath.access.infrastructure.persistence.adapter;
import com.ieltspath.search.*;
import com.ieltspath.access.application.port.KeyDistributionStore.*;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.*;
import java.util.*;
import static org.assertj.core.api.Assertions.*;

@Testcontainers(disabledWithoutDocker=true)
class AdminKeySearchIntegrationTest {
    @Container static final PostgreSQLContainer<?> DB=new PostgreSQLContainer<>("postgres:15-alpine");
    static JdbcTemplate jdbc;static JdbcKeySearchReader reader;UUID product;
    @BeforeAll static void setup(){var ds=new DriverManagerDataSource(DB.getJdbcUrl(),DB.getUsername(),DB.getPassword());Flyway.configure().dataSource(ds).locations("classpath:db/migration").load().migrate();jdbc=new JdbcTemplate(ds);var named=new NamedParameterJdbcTemplate(ds);reader=new JdbcKeySearchReader(new JdbcCursorQuery(named,CursorCodec.fromSecret("test-only-strong-cursor-secret-0123456789","access")),named);}
    @BeforeEach void clean(){jdbc.update("DELETE FROM activation_keys");jdbc.update("DELETE FROM key_batches");jdbc.update("DELETE FROM key_products");product=UUID.randomUUID();jdbc.update("INSERT INTO key_products(id,code,name,key_type,points_amount) VALUES (?,'POINTS','Điểm học tập','POINTS',10)",product);}
    @Test void batchesUseLiteralFoldedSearchAndStableKeysets(){
        batch("B-2612-001","Đợt cuối 100%_\\");batch("B-2612-002","Đợt cuối 100%_\\");batch("B-2612-003","Khác");
        var first=reader.batches(q("dot cuoi",1,null,"CODE_ASC"),"STAFF_MANAGER:a",product,null);
        assertThat(first.totalElements()).isEqualTo(2);assertThat(first.content().getFirst().code()).isEqualTo("B-2612-001");
        batch("B-2612-000","Đợt cuối");
        assertThat(reader.batches(q("dot cuoi",1,first.nextCursor(),"CODE_ASC"),"STAFF_MANAGER:a",product,null).content().getFirst().code()).isEqualTo("B-2612-002");
        assertThat(reader.batches(q("%_\\",20,null,"CODE_ASC"),"STAFF_MANAGER:a",null,null).totalElements()).isEqualTo(2);
        assertThatThrownBy(()->reader.batches(q("khac",1,first.nextCursor(),"CODE_ASC"),"STAFF_MANAGER:a",product,null)).isInstanceOf(InvalidSearchException.class);
    }
    @Test void issuedKeyScopeAndSuffixSearchNeverReturnOtherSales(){
        batch("B-2612-001","Đợt");UUID owner=UUID.randomUUID(),other=UUID.randomUUID();
        UUID a=key(1,owner,"ABCD",true),b=key(2,owner,"ABCD",true);key(3,other,"ABCD",true);key(4,owner,"ABCD",false);
        var filter=new KeyFilter(null,null,owner,false,false,null,"ABCD",true,true);
        var first=reader.keys(q("abcd",1,null,"ISSUED_DESC"),"SALES_STAFF:"+owner,filter);
        assertThat(first.totalElements()).isEqualTo(2);assertThat(first.content().getFirst().saleId()).isEqualTo(owner);
        var next=reader.keys(q("abcd",1,first.nextCursor(),"ISSUED_DESC"),"SALES_STAFF:"+owner,filter);
        assertThat(List.of(first.content().getFirst().id(),next.content().getFirst().id())).containsExactlyInAnyOrder(a,b);
        assertThatThrownBy(()->reader.keys(q("abcd",1,first.nextCursor(),"ISSUED_DESC"),"SALES_STAFF:"+other,new KeyFilter(null,null,other,false,false,null,null,true,true))).isInstanceOf(InvalidSearchException.class);
        assertThat(reader.keys(q("SECRET-FULL-CODE",20,null,"ISSUED_DESC"),"SALES_STAFF:"+owner,filter).content()).isEmpty();
    }
    @Test void aggregateFiltersAndAvailableCountPrecedePagination(){
        batch("B-2612-001","Đợt");UUID owner=UUID.randomUUID();key(1,owner,"A",false);key(2,owner,"B",true);key(3,UUID.randomUUID(),"C",false);
        var stock=reader.counts(q("diem",1,null,"AVAILABLE_DESC"),"SALES_STAFF:"+owner,false,owner,null,null,true,false);
        assertThat(stock.totalElements()).isEqualTo(1);assertThat(stock.content().getFirst().byState()).containsEntry(State.READY,1).containsEntry(State.ISSUED,1);
        assertThat(reader.holdings(List.of(owner)).get(owner).held()).isEqualTo(2);
        assertThat(reader.holdings(List.of(UUID.randomUUID()))).isEmpty();
        assertThat(reader.counts(q("",20,null,"CODE_ASC"),"STAFF_MANAGER:a",true,null,null,null,true,true).content()).isEmpty();
    }
    @Test void catalogFiltersBeforePagingAndRejectsCrossQueryCursor(){
        UUID inactive=UUID.randomUUID();jdbc.update("INSERT INTO key_products(id,code,name,key_type,points_amount,status) VALUES (?,'MORE','Điểm khác','POINTS',20,'INACTIVE')",inactive);
        assertThat(reader.products(q("diem",1,null,"NAME_ASC"),"CATALOG:a","ACTIVE","POINTS").totalElements()).isEqualTo(1);
        var page=reader.products(q("diem",1,null,"NAME_ASC"),"CATALOG:a",null,null);
        assertThat(page.hasMore()).isTrue();assertThatThrownBy(()->reader.products(q("diem",1,page.nextCursor(),"NAME_ASC"),"CATALOG:a","ACTIVE",null)).isInstanceOf(InvalidSearchException.class);
    }
    private void batch(String code,String label){jdbc.update("INSERT INTO key_batches(code,label,product_id,quantity,created_at) VALUES (?,?,?,10,'2026-12-10T00:00:00Z')",code,label,product);}
    private UUID key(int seq,UUID sale,String hint,boolean issued){UUID id=UUID.randomUUID();jdbc.update("INSERT INTO activation_keys(id,product_id,code_hash,code_hint,batch_code,seq,sale_id,issued_at,code_ciphertext) VALUES (?,?,?,?,'B-2612-001',?,?,?, 'SECRET-FULL-CODE')",id,product,id.toString(),hint,seq,sale,issued?java.sql.Timestamp.from(java.time.Instant.parse("2026-12-10T00:00:00Z")):null);return id;}
    private static SearchRequest q(String q,int size,String cursor,String sort){return new SearchRequest(q,size,cursor,true,sort);}
}
