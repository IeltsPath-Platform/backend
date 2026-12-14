package com.ieltspath.access.application.usecase;
import com.ieltspath.search.*;
import com.ieltspath.access.application.port.*;
import com.ieltspath.access.application.port.KeyDistributionStore.*;
import com.ieltspath.access.application.result.KeyProductResult;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import java.time.YearMonth;
import java.util.*;

@Service
@RequiredArgsConstructor
public class SearchKeysUseCase {
    private final KeySearchReader reader;
    private final SaleDirectory directory;
    public CursorPage<Batch> batches(SearchRequest q,String principal,UUID product,String month) {
        return reader.batches(q.withSort("CREATED_DESC",Set.of("CREATED_DESC","CREATED_ASC","CODE_ASC","CODE_DESC")),principal,product,month(month));
    }
    public CursorPage<KeyRow> batchKeys(SearchRequest q,String principal,String code,State state,UUID sale,boolean pool,boolean held) {
        if ((pool && held) || (pool && sale!=null)) throw new InvalidSearchException("INVALID_FILTER","Không thể chọn đồng thời kho chung và nhân viên giữ key.");
        return reader.keys(q.withSort("SEQUENCE_ASC",Set.of("SEQUENCE_ASC","SEQUENCE_DESC")),principal,
                new KeyFilter(code,state,sale,pool,held,null,q.q(),false,false));
    }
    public CursorPage<KeyRow> issued(SearchRequest q,UUID sale,UUID product,State state) {
        return reader.keys(q.withSort("ISSUED_DESC",Set.of("ISSUED_DESC","ISSUED_ASC")),"SALES_STAFF:"+sale,
                new KeyFilter(null,state,sale,false,false,product,q.q(),true,true));
    }
    public CursorPage<KeyProductResult> products(SearchRequest q,String principal,String status,String keyType) {
        if(status!=null&&!Set.of("ACTIVE","INACTIVE").contains(status)||keyType!=null&&!Set.of("POINTS","PREMIUM").contains(keyType))
            throw new InvalidSearchException("INVALID_FILTER","Loại hoặc trạng thái sản phẩm không hợp lệ.");
        return reader.products(q.withSort("CODE_ASC",Set.of("CODE_ASC","CODE_DESC","NAME_ASC","NAME_DESC")),principal,status,keyType);
    }
    public CursorPage<Counts> counts(SearchRequest q,String principal,boolean batch,UUID sale,UUID product,String month,boolean availableOnly,boolean poolOnly) {
        return reader.counts(q.withSort(batch?"CODE_DESC":"NAME_ASC",Set.of("CODE_ASC","CODE_DESC","NAME_ASC","NAME_DESC","AVAILABLE_ASC","AVAILABLE_DESC")),
                principal,batch,sale,product,month(month),availableOnly,poolOnly);
    }
    /** User performs filtering/sort/keyset. Enrichment is bounded and never changes that order. No transaction covers HTTP. */
    public CursorPage<KeyBatchUseCases.SaleView> sales(SearchRequest q,Boolean active) {
        var page=directory.search(q.withSort("NAME_ASC",Set.of("NAME_ASC","NAME_DESC")),active);
        var holdings=reader.holdings(page.content().stream().map(SaleDirectory.SaleAccount::id).toList());
        return page.map(a->{var h=holdings.get(a.id());return new KeyBatchUseCases.SaleView(a.id(),a.displayName(),a.active(),h==null?0:h.held(),h==null?0:h.issued(),h==null?0:h.activated());});
    }
    private static String month(String value) {
        if(value==null)return null;
        try { if(!value.matches("\\d{4}-\\d{2}"))throw new IllegalArgumentException();return YearMonth.parse(value).toString(); }
        catch(RuntimeException invalid){throw new InvalidSearchException("INVALID_MONTH","Tháng phải có định dạng năm-tháng hợp lệ.");}
    }
    public List<SaleDirectory.SaleAccount> salesByIds(List<UUID> ids) {
        if(ids==null || ids.isEmpty() || ids.size()>50 || ids.stream().anyMatch(Objects::isNull))
            throw new InvalidSearchException("INVALID_IDS", "Vui lòng chọn từ 1 đến 50 nhân viên.");
        return directory.lookup(ids.stream().distinct().toList());
    }
}
