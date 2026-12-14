package com.ieltspath.access.application.port;
import com.ieltspath.search.*;
import com.ieltspath.access.application.result.KeyProductResult;
import com.ieltspath.access.application.port.KeyDistributionStore.*;
import java.util.*;

public interface KeySearchReader {
    CursorPage<Batch> batches(SearchRequest query,String principal,UUID productId,String month);
    CursorPage<KeyRow> keys(SearchRequest query,String principal,KeyFilter filter);
    CursorPage<KeyProductResult> products(SearchRequest query,String principal,String status,String keyType);
    CursorPage<Counts> counts(SearchRequest query,String principal,boolean byBatch,UUID saleId,UUID productId,String month,boolean availableOnly,boolean poolOnly);
    Map<UUID,SaleHolding> holdings(List<UUID> ids);
}
