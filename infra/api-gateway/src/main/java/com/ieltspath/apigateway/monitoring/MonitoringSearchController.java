package com.ieltspath.apigateway.monitoring;
import com.ieltspath.apigateway.service.InternalJwtService;
import com.ieltspath.search.*;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;
import reactor.core.publisher.Mono;
import java.util.UUID;

/** The existing /api/admin/system/** security rule requires ADMIN on every request. */
@RestController
@RequestMapping("/api/admin/system")
public class MonitoringSearchController {
    private final MonitoringSearchService search;
    private final InternalJwtService tokens;
    public MonitoringSearchController(MonitoringSearchService search,InternalJwtService tokens) { this.search=search;this.tokens=tokens; }
    @GetMapping("/services/search")
    public Mono<MonitoringSearchService.Page<ServiceHealth>> services(@AuthenticationPrincipal Jwt principal,
            @RequestParam(defaultValue="") String q,@RequestParam(defaultValue="20") int size,
            @RequestParam(required=false) String cursor,@RequestParam(defaultValue="false") boolean includeTotal,
            @RequestParam(defaultValue="") String sort,@RequestParam(defaultValue="") String status) {
        return search.services(principal.getSubject(),new SearchRequest(q,size,cursor,includeTotal,sort),status);
    }
    @GetMapping("/dead-letter-queues/search")
    public Mono<MonitoringSearchService.Page<DeadLetterMetadataClient.QueueMetadata>> queues(@AuthenticationPrincipal Jwt principal,
            @RequestParam(defaultValue="") String q,@RequestParam(defaultValue="20") int size,
            @RequestParam(required=false) String cursor,@RequestParam(defaultValue="false") boolean includeTotal,
            @RequestParam(defaultValue="") String sort,@RequestParam(defaultValue="") String service,
            @RequestParam(defaultValue="false") boolean includeEmpty,
            @RequestHeader(name="X-Correlation-Id",required=false) String correlation) {
        return search.queues(principal.getSubject(),"Bearer "+tokens.createToken(principal),correlation==null?UUID.randomUUID().toString():correlation,
                new SearchRequest(q,size,cursor,includeTotal,sort),service,includeEmpty);
    }
}
