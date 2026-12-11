package com.ieltspath.access.infrastructure.persistence.adapter;

import com.ieltspath.search.*;
import com.ieltspath.access.application.port.KeySearchReader;
import com.ieltspath.access.application.port.KeyDistributionStore.*;
import com.ieltspath.access.application.result.KeyProductResult;
import com.ieltspath.access.domain.vo.*;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.namedparam.*;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;
import java.sql.*;
import java.time.Instant;
import java.util.*;

@Repository
@RequiredArgsConstructor
@Transactional(readOnly=true, isolation=org.springframework.transaction.annotation.Isolation.REPEATABLE_READ)
public class JdbcKeySearchReader implements KeySearchReader {
    private final JdbcCursorQuery pages;
    private final NamedParameterJdbcTemplate jdbc;
    private static final String STATE = "CASE WHEN k.status='REDEEMED' THEN 'ACTIVATED' WHEN k.status='REVOKED' THEN 'REVOKED' "
            + "WHEN k.status='EXPIRED' OR (k.expires_at IS NOT NULL AND k.expires_at<CURRENT_TIMESTAMP) THEN 'EXPIRED' "
            + "WHEN k.issued_at IS NOT NULL THEN 'ISSUED' ELSE 'READY' END";

    @Override public CursorPage<Batch> batches(SearchRequest q,String principal,UUID product,String month) {
        var p=params(q); String where="FROM key_batches b JOIN key_products p ON p.id=b.product_id WHERE 1=1";
        if(product!=null){where+=" AND b.product_id=:product";p.addValue("product",product);}
        where+=month(p,month);
        if(!q.q().isEmpty())where+=" AND (search_fold(b.code) LIKE :q ESCAPE '\\' OR search_fold(b.label) LIKE :q ESCAPE '\\')";
        var order=List.of(new JdbcCursorQuery.Order(q.sort().startsWith("CODE")?"b.code COLLATE \"C\"":"b.created_at",q.sort().startsWith("CODE")?"text":"timestamptz",q.sort().endsWith("DESC")),
                new JdbcCursorQuery.Order("b.code COLLATE \"C\"","text",q.sort().endsWith("DESC")));
        var page=pages.page("b.code,b.label,b.product_id,p.name AS product_name,b.quantity,b.expires_on,b.created_at,b.created_by",where,p,q,
                SearchScope.of("batches",principal,q,p.getValues()),order,(r,n)->new Batch(r.getString("code"),r.getString("label"),r.getObject("product_id",UUID.class),
                        r.getString("product_name"),r.getInt("quantity"),r.getObject("expires_on",java.time.LocalDate.class),instant(r,"created_at"),r.getObject("created_by",UUID.class),Map.of(),0));
        if(page.content().isEmpty())return page;
        var counts=new HashMap<String,Map<State,Integer>>();var pools=new HashMap<String,Integer>();
        jdbc.query("SELECT k.batch_code,"+STATE+" AS state,k.sale_id IS NULL AS pooled,count(*) AS n FROM activation_keys k WHERE k.batch_code IN (:codes) GROUP BY k.batch_code,state,pooled",
                Map.of("codes",page.content().stream().map(Batch::code).toList()),r->{String code=r.getString("batch_code");var state=State.valueOf(r.getString("state"));
                    counts.computeIfAbsent(code,k->new EnumMap<>(State.class)).merge(state,r.getInt("n"),Integer::sum);
                    if(state==State.READY&&r.getBoolean("pooled"))pools.merge(code,r.getInt("n"),Integer::sum);});
        return page.map(b->{var c=new EnumMap<State,Integer>(State.class);for(var s:State.values())c.put(s,counts.getOrDefault(b.code(),Map.of()).getOrDefault(s,0));
            return new Batch(b.code(),b.label(),b.productId(),b.productName(),b.quantity(),b.expiresOn(),b.createdAt(),b.createdBy(),c,pools.getOrDefault(b.code(),0));});
    }
    @Override public CursorPage<KeyRow> keys(SearchRequest q,String principal,KeyFilter f) {
        var p=params(q);String where="FROM activation_keys k JOIN key_products p ON p.id=k.product_id WHERE k.batch_code IS NOT NULL";
        if(f.batchCode()!=null){where+=" AND k.batch_code=:batch";p.addValue("batch",f.batchCode());}
        if(f.saleId()!=null){where+=" AND k.sale_id=:sale";p.addValue("sale",f.saleId());}
        if(f.productId()!=null){where+=" AND k.product_id=:product";p.addValue("product",f.productId());}
        if(f.state()!=null){where+=" AND ("+STATE+")=:state";p.addValue("state",f.state().name());}
        if(f.pool())where+=" AND k.sale_id IS NULL";
        if(f.held())where+=" AND k.sale_id IS NOT NULL";
        if(f.issuedOnly())where+=" AND k.issued_at IS NOT NULL";
        if(!q.q().isEmpty())where+=" AND search_fold(k.code_hint) LIKE :q ESCAPE '\\'";
        var scope=new HashMap<String,Object>(p.getValues());scope.put("pool",f.pool());scope.put("held",f.held());scope.put("issuedOnly",f.issuedOnly());
        var order=List.of(new JdbcCursorQuery.Order(f.issuedOnly()?"k.issued_at":"COALESCE(k.seq,0)",f.issuedOnly()?"timestamptz":"integer",q.sort().endsWith("DESC")),
                new JdbcCursorQuery.Order("k.id","uuid",q.sort().endsWith("DESC")));
        return pages.page("k.id,k.batch_code,COALESCE(k.seq,0) AS seq,k.product_id,p.name AS product_name,k.code_hint,("+STATE+") AS state,k.sale_id,k.issued_at,k.redeemed_at,k.revoked_at,k.expires_at,k.note,k.code_ciphertext IS NOT NULL AS code_stored",
                where,p,q,SearchScope.of("keys",principal,q,scope),order,(r,n)->new KeyRow(r.getObject("id",UUID.class),r.getString("batch_code"),r.getInt("seq"),r.getObject("product_id",UUID.class),r.getString("product_name"),r.getString("code_hint"),State.valueOf(r.getString("state")),
                        r.getObject("sale_id",UUID.class),instant(r,"issued_at"),instant(r,"redeemed_at"),instant(r,"revoked_at"),instant(r,"expires_at"),r.getString("note"),r.getBoolean("code_stored")));
    }
    @Override public CursorPage<KeyProductResult> products(SearchRequest q,String principal,String status,String type) {
        var p=params(q);String where="FROM key_products p WHERE 1=1";
        if(status!=null){where+=" AND p.status=:status";p.addValue("status",status);}
        if(type!=null){where+=" AND p.key_type=:type";p.addValue("type",type);}
        if(!q.q().isEmpty())where+=" AND (search_fold(p.code) LIKE :q ESCAPE '\\' OR search_fold(p.name) LIKE :q ESCAPE '\\')";
        return pages.page("p.*",where,p,q,SearchScope.of("key-products",principal,q,p.getValues()),
                List.of(new JdbcCursorQuery.Order("search_fold(p."+(q.sort().startsWith("NAME")?"name":"code")+") COLLATE \"C\"","text",q.sort().endsWith("DESC")),new JdbcCursorQuery.Order("p.id","uuid",q.sort().endsWith("DESC"))),
                (r,n)->new KeyProductResult(r.getObject("id",UUID.class),r.getString("code"),r.getString("name"),KeyType.valueOf(r.getString("key_type")),r.getObject("points_amount",Integer.class),r.getObject("plan_id",UUID.class),r.getObject("premium_days",Integer.class),r.getObject("human_grading_credits",Integer.class),PlanStatus.valueOf(r.getString("status")),instant(r,"created_at"),instant(r,"updated_at")));
    }
    @Override public CursorPage<Counts> counts(SearchRequest q,String principal,boolean batch,UUID sale,UUID product,String month,boolean availableOnly,boolean poolOnly) {
        var p=params(q);String where=" WHERE 1=1";
        if(sale!=null){where+=" AND k.sale_id=:sale";p.addValue("sale",sale);}
        if(product!=null){where+=" AND k.product_id=:product";p.addValue("product",product);}
        if(poolOnly)where+=" AND k.sale_id IS NULL";
        where+=month(p,month);
        String key=batch?"b.code":"p.id::text",label=batch?(sale==null?"b.label":"p.name"):"p.name",code=batch?"b.code":"p.code";
        String inner="SELECT "+key+" AS key,"+label+" AS label,"+code+" AS code,("+STATE+") AS state FROM activation_keys k JOIN key_products p ON p.id=k.product_id "+(sale==null||batch?"JOIN":"LEFT JOIN")+" key_batches b ON b.code=k.batch_code"+where;
        String aggregate="SELECT key,label,code";
        for(var s:State.values())aggregate+=",count(*) FILTER(WHERE state='"+s.name()+"') AS n_"+s.name().toLowerCase(Locale.ROOT);
        aggregate+=" FROM ("+inner+") filtered GROUP BY key,label,code";
        String outer="FROM ("+aggregate+") g WHERE 1=1";
        if(!q.q().isEmpty())outer+=" AND (search_fold(g.code) LIKE :q ESCAPE '\\' OR search_fold(g.label) LIKE :q ESCAPE '\\')";
        if(availableOnly)outer+=" AND g.n_ready>0";
        var filters=new HashMap<String,Object>(p.getValues());filters.put("availableOnly",availableOnly);filters.put("poolOnly",poolOnly);filters.put("byBatch",batch);
        String field=q.sort().startsWith("AVAILABLE")?"g.n_ready":"search_fold(g."+(q.sort().startsWith("NAME")?"label":"code")+") COLLATE \"C\"";
        return pages.page("g.*",outer,p,q,SearchScope.of("stock-counts",principal,q,filters),List.of(new JdbcCursorQuery.Order(field,q.sort().startsWith("AVAILABLE")?"bigint":"text",q.sort().endsWith("DESC")),new JdbcCursorQuery.Order("g.key COLLATE \"C\"","text",q.sort().endsWith("DESC"))),
                (r,n)->{var counts=new EnumMap<State,Integer>(State.class);for(var s:State.values())counts.put(s,r.getInt("n_"+s.name().toLowerCase(Locale.ROOT)));return new Counts(r.getString("key"),r.getString("label"),counts);});
    }
    @Override public Map<UUID,SaleHolding> holdings(List<UUID> ids) {
        if(ids.isEmpty())return Map.of();
        if(ids.size()>50)throw new IllegalArgumentException("Chỉ được tổng hợp tối đa 50 nhân viên mỗi lượt.");
        Map<UUID,SaleHolding> found=new HashMap<>();
        jdbc.query("SELECT sale_id,count(*) FILTER(WHERE status<>'REVOKED') AS held,count(*) FILTER(WHERE issued_at IS NOT NULL AND status<>'REVOKED') AS issued,count(*) FILTER(WHERE status='REDEEMED') AS activated FROM activation_keys WHERE sale_id IN (:ids) GROUP BY sale_id",
                Map.of("ids",ids),r->{var id=r.getObject("sale_id",UUID.class);found.put(id,new SaleHolding(id,r.getInt("held"),r.getInt("issued"),r.getInt("activated")));});
        return found;
    }
    private static MapSqlParameterSource params(SearchRequest q){return new MapSqlParameterSource("q",SearchText.contains(q.q()));}
    private static String month(MapSqlParameterSource p,String month){if(month==null)return "";p.addValue("month",month);return " AND to_char(b.created_at AT TIME ZONE 'Asia/Ho_Chi_Minh','YYYY-MM')=:month";}
    private static Instant instant(ResultSet r,String field)throws SQLException{var value=r.getTimestamp(field);return value==null?null:value.toInstant();}
}
