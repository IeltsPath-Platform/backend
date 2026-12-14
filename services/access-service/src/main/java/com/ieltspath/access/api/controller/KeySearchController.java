package com.ieltspath.access.api.controller;
import com.ieltspath.search.*;
import com.ieltspath.access.application.usecase.SearchKeysUseCase;
import com.ieltspath.access.application.port.KeyDistributionStore.State;
import com.ieltspath.access.api.dto.response.KeyDistributionResponses.*;
import com.ieltspath.access.api.dto.response.KeyProductResponse;
import com.ieltspath.commonsecurity.currentuser.CurrentUserProvider;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import java.util.UUID;

@RestController
@RequestMapping("/api/access")
@RequiredArgsConstructor
public class KeySearchController {
    private final SearchKeysUseCase search;
    private final CurrentUserProvider current;
    public record Query(String q,Integer size,String cursor,Boolean includeTotal,String sort) {
        SearchRequest request(){return new SearchRequest(q,size==null?20:size,cursor,Boolean.TRUE.equals(includeTotal),sort);}
    }
    @GetMapping("/manager/batches/search") @PreAuthorize("hasRole('STAFF_MANAGER')")
    public CursorPage<BatchResponse> batches(@ModelAttribute Query q,@RequestParam(required=false) UUID productId,@RequestParam(required=false) String month){
        return search.batches(q.request(),manager(),productId,month).map(BatchResponse::from);
    }
    @GetMapping("/manager/batches/{code}/keys/search") @PreAuthorize("hasRole('STAFF_MANAGER')")
    public CursorPage<KeyResponse> keys(@PathVariable String code,@ModelAttribute Query q,@RequestParam(required=false) State state,
            @RequestParam(required=false) UUID saleId,@RequestParam(defaultValue="false") boolean pool,@RequestParam(defaultValue="false") boolean held){
        return search.batchKeys(q.request(),manager(),code,state,saleId,pool,held).map(KeyResponse::from);
    }
    @GetMapping("/sale/issued/search") @PreAuthorize("hasRole('SALES_STAFF')")
    public CursorPage<KeyResponse> issued(@ModelAttribute Query q,@RequestParam(required=false) UUID productId,@RequestParam(required=false) State state){
        return search.issued(q.request(),current.requireUserId(),productId,state).map(KeyResponse::from);
    }
    @GetMapping("/manager/sales/search") @PreAuthorize("hasRole('STAFF_MANAGER')")
    public CursorPage<SaleResponse> sales(@ModelAttribute Query q,@RequestParam(required=false) Boolean active){return search.sales(q.request(),active).map(SaleResponse::from);}
    @GetMapping("/key-products/search") @PreAuthorize("isAuthenticated()")
    public CursorPage<KeyProductResponse> products(@ModelAttribute Query q,@RequestParam(required=false) String status,@RequestParam(required=false) String keyType){
        return search.products(q.request(),"CATALOG:"+current.requireUserId()+":"+current.requireRoles().stream().sorted().toList(),status,keyType).map(KeyProductResponse::from);
    }
    @GetMapping("/manager/overview/{group}/search") @PreAuthorize("hasRole('STAFF_MANAGER')")
    public CursorPage<CountsResponse> overview(@PathVariable String group,@ModelAttribute Query q,@RequestParam(required=false) UUID productId,
            @RequestParam(required=false) String month,@RequestParam(defaultValue="false") boolean availableOnly,@RequestParam(defaultValue="false") boolean poolOnly){
        return search.counts(q.request(),manager(),batch(group),null,productId,month,availableOnly,poolOnly).map(CountsResponse::from);
    }
    @GetMapping("/sale/stock/{group}/search") @PreAuthorize("hasRole('SALES_STAFF')")
    public CursorPage<CountsResponse> stock(@PathVariable String group,@ModelAttribute Query q,@RequestParam(required=false) UUID productId,
            @RequestParam(defaultValue="false") boolean availableOnly){
        return search.counts(q.request(),"SALES_STAFF:"+current.requireUserId(),batch(group),current.requireUserId(),productId,null,availableOnly,false).map(CountsResponse::from);
    }
    private String manager(){return "STAFF_MANAGER:"+current.requireUserId();}
    public record SalesLookup(java.util.List<UUID> ids) {}
    @PostMapping("/manager/sales/lookup") @PreAuthorize("hasRole('STAFF_MANAGER')")
    public java.util.List<com.ieltspath.access.application.port.SaleDirectory.SaleAccount> salesLookup(@RequestBody SalesLookup request) {
        return search.salesByIds(request.ids());
    }
    private static boolean batch(String group){if(!group.equals("batches")&&!group.equals("products"))throw new InvalidSearchException("INVALID_FILTER","Nhóm thống kê không hợp lệ.");return group.equals("batches");}
}
