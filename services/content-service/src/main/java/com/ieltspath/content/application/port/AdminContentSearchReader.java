package com.ieltspath.content.application.port;

import com.ieltspath.search.SearchRequest;
import java.util.List;
import java.util.Map;

/** Bounded Content read models; adapters apply the complete predicate before the continuation. */
public interface AdminContentSearchReader {
    enum Resource { COURSES, CURRICULUM, TOPICS, LESSONS, KNOWLEDGE_POINTS, RELATIONS, CONTEXT, HEALTH,
        ERROR_TYPES, QUESTIONS, PACKAGES, AI_DRAFTS, RUBRICS, RUBRIC_VERSIONS, WRITING_COVERAGE, COVERAGE_PACKAGES }
    record Query(Resource resource, SearchRequest request, Map<String, List<String>> filters, List<String> after) {}
    record Row(Map<String, Object> data, String key, String id) {}
    record Result(List<Row> rows, Long total) {}
    Result search(Query query);
    Map<String, Map<String, Long>> summary(Query query);
}
