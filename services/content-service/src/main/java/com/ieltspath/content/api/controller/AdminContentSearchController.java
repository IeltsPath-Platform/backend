package com.ieltspath.content.api.controller;

import com.ieltspath.commonsecurity.currentuser.CurrentUserProvider;
import com.ieltspath.content.application.port.AdminContentSearchReader.Resource;
import com.ieltspath.content.application.usecase.SearchAdminContentUseCase;
import com.ieltspath.content.domain.vo.MediaReferencePolicy;
import com.ieltspath.content.domain.vo.AssetType;
import com.ieltspath.search.*;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.util.MultiValueMap;
import org.springframework.web.bind.annotation.*;
import java.util.*;

@RestController
@RequestMapping("/api/content/admin")
@PreAuthorize("hasAnyRole('CONTENT_AUTHOR', 'EXAMINER')")
public class AdminContentSearchController {
    private final SearchAdminContentUseCase search;
    private final CurrentUserProvider currentUser;
    private final MediaReferencePolicy media;
    public AdminContentSearchController(SearchAdminContentUseCase search, CurrentUserProvider currentUser, MediaReferencePolicy media) {
        this.search = search;
        this.currentUser = currentUser;
        this.media = media;
    }

    @GetMapping("/courses/search")
    public CursorPage<Map<String, Object>> courses(@RequestParam MultiValueMap<String, String> params) {
        return execute(Resource.COURSES, params);
    }
    @GetMapping("/curriculum/search")
    public CursorPage<Map<String, Object>> curriculum(@RequestParam MultiValueMap<String, String> params) {
        return execute(Resource.CURRICULUM, params);
    }
    @GetMapping("/topics/search")
    public CursorPage<Map<String, Object>> topics(@RequestParam MultiValueMap<String, String> params) {
        return execute(Resource.TOPICS, params);
    }
    @GetMapping("/knowledge-points/search")
    public CursorPage<Map<String, Object>> knowledgePoints(@RequestParam MultiValueMap<String, String> params) {
        return execute(Resource.KNOWLEDGE_POINTS, params);
    }
    @GetMapping("/error-types/search")
    public CursorPage<Map<String, Object>> errorTypes(@RequestParam MultiValueMap<String, String> params) {
        return execute(Resource.ERROR_TYPES, params);
    }
    @GetMapping("/questions/search")
    public CursorPage<Map<String, Object>> questions(@RequestParam MultiValueMap<String, String> params) {
        return execute(Resource.QUESTIONS, params);
    }
    @GetMapping("/packages/search")
    public CursorPage<Map<String, Object>> packages(@RequestParam MultiValueMap<String, String> params) {
        return execute(Resource.PACKAGES, params);
    }
    @GetMapping("/ai-drafts/search")
    public CursorPage<Map<String, Object>> aiDrafts(@RequestParam MultiValueMap<String, String> params) {
        return execute(Resource.AI_DRAFTS, params);
    }
    @GetMapping("/rubrics/search")
    public CursorPage<Map<String, Object>> rubrics(@RequestParam MultiValueMap<String, String> params) {
        return execute(Resource.RUBRICS, params);
    }
    @GetMapping("/writing-review-coverage/search")
    public CursorPage<Map<String, Object>> writingCoverage(@RequestParam MultiValueMap<String, String> params) {
        return execute(Resource.WRITING_COVERAGE, params);
    }
    @GetMapping("/topics/{id}/lessons/search")
    public CursorPage<Map<String, Object>> lessons(@PathVariable UUID id, @RequestParam MultiValueMap<String, String> params) {
        params.set("topicId", id.toString());
        return execute(Resource.LESSONS, params);
    }
    @GetMapping("/knowledge-points/{id}/relations/search")
    public CursorPage<Map<String, Object>> relations(@PathVariable UUID id, @RequestParam MultiValueMap<String, String> params) {
        params.set("knowledgePointId", id.toString());
        return execute(Resource.RELATIONS, params);
    }
    @GetMapping("/knowledge-tree/health/search")
    public CursorPage<Map<String, Object>> health(@RequestParam MultiValueMap<String, String> params) {
        return execute(Resource.HEALTH, params);
    }
    @GetMapping("/knowledge-points/context/search")
    public CursorPage<Map<String, Object>> context(@RequestParam MultiValueMap<String, String> params) {
        return execute(Resource.CONTEXT, params);
    }
    @GetMapping("/rubrics/versions/search")
    @PreAuthorize("hasRole('CONTENT_AUTHOR')")
    public CursorPage<Map<String, Object>> versions(@RequestParam MultiValueMap<String, String> params) {
        return execute(Resource.RUBRIC_VERSIONS, params);
    }
    @GetMapping("/writing-review-coverage/{code}/packages/search")
    @PreAuthorize("hasRole('CONTENT_AUTHOR')")
    public CursorPage<Map<String, Object>> coveragePackages(@PathVariable String code, @RequestParam MultiValueMap<String, String> params) {
        params.set("knowledgePointCode", code);
        return execute(Resource.COVERAGE_PACKAGES, params);
    }
    @GetMapping("/packages/summary")
    @PreAuthorize("hasRole('CONTENT_AUTHOR')")
    public Map<String, Map<String, Long>> packageSummary(@RequestParam MultiValueMap<String, String> params) {
        return search.summary(Resource.PACKAGES, request(params), params, currentUser.requireUserId(), currentUser.requireRoles());
    }
    @GetMapping("/writing-review-coverage/summary")
    @PreAuthorize("hasRole('CONTENT_AUTHOR')")
    public Map<String, Map<String, Long>> coverageSummary(@RequestParam MultiValueMap<String, String> params) {
        return search.summary(Resource.WRITING_COVERAGE, request(params), params, currentUser.requireUserId(), currentUser.requireRoles());
    }
    private CursorPage<Map<String, Object>> execute(Resource resource, MultiValueMap<String, String> params) {
        var page = search.search(resource, request(params), params, currentUser.requireUserId(), currentUser.requireRoles());
        if (resource != Resource.COURSES) return page;
        return page.map(row -> {
            var result = new LinkedHashMap<>(row);
            for (String field : List.of("coverImageUrl", "bannerImageUrl")) {
                if (result.get(field) instanceof String reference && reference.startsWith("content-image/")) {
                    try { result.put(field, media.resolve(AssetType.IMAGE, reference)); }
                    catch (RuntimeException unavailable) { result.put(field, null); }
                }
            }
            return result;
        });
    }
    private static SearchRequest request(MultiValueMap<String, String> params) {
        try {
            for (String scalar : List.of("q", "size", "cursor", "includeTotal", "sort")) {
                if (params.containsKey(scalar) && params.get(scalar).size() != 1) throw new IllegalArgumentException();
            }
            String total = params.getFirst("includeTotal");
            if (total != null && !Set.of("true", "false").contains(total)) throw new IllegalArgumentException();
            return new SearchRequest(params.getFirst("q"), params.containsKey("size") ? Integer.parseInt(params.getFirst("size")) : 20,
                    params.getFirst("cursor"), Boolean.parseBoolean(total), params.getFirst("sort"));
        } catch (InvalidSearchException ex) { throw ex; }
        catch (IllegalArgumentException ex) { throw new InvalidSearchException("INVALID_QUERY", "Tham số tìm kiếm không hợp lệ."); }
    }
}
