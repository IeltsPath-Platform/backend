package com.ieltspath.library.api.controller;
import com.ieltspath.search.*;
import com.ieltspath.library.application.usecase.SearchAdminVocabularyUseCase;
import com.ieltspath.library.application.result.*;
import com.ieltspath.commonsecurity.currentuser.CurrentUserProvider;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import java.util.*;

@RestController @RequiredArgsConstructor
@RequestMapping("/api/content/admin/vocabulary")
@PreAuthorize("hasRole('CONTENT_AUTHOR')")
public class VocabularySearchController {
    private final SearchAdminVocabularyUseCase search;
    private final CurrentUserProvider current;
    public record Query(String q,Integer size,String cursor,Boolean includeTotal,String sort){
        SearchRequest request(){return new SearchRequest(q,size==null?20:size,cursor,Boolean.TRUE.equals(includeTotal),sort);}
    }
    public record Ids(List<UUID> ids){}
    @GetMapping("/items/search")
    public CursorPage<CatalogItemResult> items(@ModelAttribute Query q,@RequestParam(required=false) String lang,
            @RequestParam(required=false) String cefr,@RequestParam(required=false) UUID topicId,@RequestParam(required=false) UUID setId,@RequestParam(required=false) String status,
            @RequestParam(required=false) String senseStatus){
        return search.items(q.request(),principal(),lang,cefr,topicId,setId,status,senseStatus);
    }
    @GetMapping("/sets/{setId}/words/search")
    public CursorPage<CatalogItemResult> words(@PathVariable UUID setId,@ModelAttribute Query q,@RequestParam(required=false) UUID topicId){
        return search.items(q.request(),principal(),"all",null,topicId,setId,null);
    }
    @GetMapping("/topics/search")
    public CursorPage<VocabularyTopicResult> topics(@ModelAttribute Query q,@RequestParam(required=false) String status){return search.topics(q.request(),principal(),status);}
    @GetMapping("/sets/search")
    public CursorPage<VocabularySetResult> sets(@ModelAttribute Query q,@RequestParam(required=false) String kind,
            @RequestParam(required=false) UUID topicId,@RequestParam(required=false) String status,@RequestParam(required=false) String cefr){return search.sets(q.request(),principal(),kind,topicId,status,cefr);}
    @PostMapping("/topics/lookup")
    public List<VocabularyTopicResult> topicsByIds(@RequestBody Ids body){return search.topicsByIds(body.ids());}
    @PostMapping("/items/lookup")
    public List<CatalogItemResult> itemsByIds(@RequestBody Ids body){return search.itemsByIds(body.ids());}
    private String principal(){return "CONTENT_AUTHOR:"+current.requireUserId();}
}
