package com.ieltspath.content.application.usecase;

import com.ieltspath.content.application.port.AdminContentSearchReader;
import com.ieltspath.content.application.port.AdminContentSearchReader.Resource;
import com.ieltspath.search.*;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import java.math.BigDecimal;
import java.util.*;

@Service
@Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
public class SearchAdminContentUseCase {
    private final AdminContentSearchReader reader;
    private final CursorCodec cursors;
    public SearchAdminContentUseCase(AdminContentSearchReader reader, CursorCodec cursors) {
        this.reader = reader;
        this.cursors = cursors;
    }

    public CursorPage<Map<String, Object>> search(Resource resource, SearchRequest request,
            Map<String, List<String>> supplied, UUID principal, Set<String> roles) {
        var query = query(resource, request, supplied, principal, roles);
        String scope = SearchScope.of(resource.name(), principal.toString(), query.request(), query.filters());
        var result = reader.search(new AdminContentSearchReader.Query(resource, query.request(), query.filters(),
                cursors.decode(request.cursor(), scope)));
        return CursorPage.from(result.rows(), request.size(), result.total(),
                row -> cursors.encode(scope, List.of(row.key(), row.id()))).map(AdminContentSearchReader.Row::data);
    }

    public Map<String, Map<String, Long>> summary(Resource resource, SearchRequest request,
            Map<String, List<String>> supplied, UUID principal, Set<String> roles) {
        return reader.summary(query(resource, request, supplied, principal, roles));
    }

    private AdminContentSearchReader.Query query(Resource resource, SearchRequest request,
            Map<String, List<String>> supplied, UUID principal, Set<String> roles) {
        boolean author = roles.contains("CONTENT_AUTHOR");
        boolean examinerResource = Set.of(Resource.COURSES, Resource.KNOWLEDGE_POINTS,
                Resource.RELATIONS, Resource.CONTEXT, Resource.HEALTH, Resource.ERROR_TYPES).contains(resource);
        if (!author && !(examinerResource && roles.contains("EXAMINER")))
            throw new AccessDeniedException("Bạn không có quyền xem danh sách này.");
        Map<String, List<String>> filters = new TreeMap<>();
        Set<String> allowed = allowed(resource);
        supplied.forEach((key, values) -> {
            if (Set.of("q", "size", "cursor", "includeTotal", "sort").contains(key)) return;
            if (!allowed.contains(key)) throw invalid();
            List<String> parsed = values.stream().flatMap(value -> Arrays.stream(value.split(",", -1)))
                    .map(String::strip).filter(value -> !value.isEmpty()).distinct().sorted().toList();
            if (parsed.isEmpty() || parsed.size() > 50 || parsed.stream().anyMatch(v -> v.length() > 150)) throw invalid();
            if (Set.of("onlyFree", "standalone", "active", "includeInactive", "flagged", "direction").contains(key) && parsed.size() != 1) throw invalid();
            if (parsed.contains("unassigned") && (resource != Resource.TOPICS || parsed.size() != 1)) throw invalid();
            parsed.forEach(value -> validate(resource, key, value));
            filters.put(key, parsed);
        });
        filters.put("_author", List.of(Boolean.toString(author)));
        filters.put("_principal", List.of(principal.toString()));
        String defaultSort = switch (resource) {
            case COURSES -> "band";
            case TOPICS, LESSONS -> "order";
            case AI_DRAFTS -> "createdAtDesc";
            case WRITING_COVERAGE -> "coverage";
            case RUBRIC_VERSIONS -> "versionDesc";
            default -> "code";
        };
        Set<String> sorts = new HashSet<>(Set.of("code", "codeDesc", "name", "nameDesc", "createdAt", "createdAtDesc"));
        sorts.add(defaultSort);
        if (resource == Resource.PACKAGES) sorts.add("updatedAtDesc");
        if (resource == Resource.KNOWLEDGE_POINTS) sorts.add("cefrDesc");
        if (resource == Resource.TOPICS || resource == Resource.LESSONS) sorts.add("orderDesc");
        String canonicalSort = switch (request.sort()) {
            case "CODE_ASC" -> "code"; case "CODE_DESC" -> "codeDesc";
            case "NAME_ASC" -> "name"; case "NAME_DESC" -> "nameDesc";
            case "CREATED_AT_ASC" -> "createdAt"; case "CREATED_AT_DESC" -> "createdAtDesc";
            case "UPDATED_AT_DESC" -> "updatedAtDesc"; case "ORDER_ASC" -> "order"; case "ORDER_DESC" -> "orderDesc";
            case "BAND_ASC" -> "band"; case "COVERAGE_ASC" -> "coverage"; case "VERSION_DESC" -> "versionDesc";
            default -> request.sort();
        };
        request = new SearchRequest(request.q(), request.size(), request.cursor(), request.includeTotal(), canonicalSort);
        return new AdminContentSearchReader.Query(resource, request.withSort(defaultSort, sorts),
                Collections.unmodifiableMap(filters), List.of());
    }

    private static Set<String> allowed(Resource resource) {
        String fields = switch (resource) {
            case COURSES -> "status band ids";
            case CURRICULUM -> "courseId kind status";
            case TOPICS -> "courseId parentId status skill ids excludeTreeId";
            case LESSONS -> "topicId courseId status ids";
            case KNOWLEDGE_POINTS -> "courseId topicId skill kind cefrLevel status includeInactive ids codes excludeId flagged issue";
            case RELATIONS -> "knowledgePointId direction status includeInactive";
            case CONTEXT -> "knowledgePointIds includeInactive";
            case HEALTH -> "issue skill courseId";
            case ERROR_TYPES -> "category reviewStatus active status knowledgePointId ids skill codes";
            case QUESTIONS -> "skill purpose status importRef onlyFree exceptBlockId knowledgePointIds ids";
            case PACKAGES -> "type status skill accessLevel standalone courseId topicId lessonId knowledgePointId placementPool excludeType scope sourceCode partNo ids";
            case AI_DRAFTS -> "kind status";
            case RUBRICS, RUBRIC_VERSIONS -> "task status code";
            case WRITING_COVERAGE -> "cefrLevel coverage";
            case COVERAGE_PACKAGES -> "knowledgePointCode";
        };
        return Set.of(fields.split(" "));
    }

    private static void validate(Resource resource, String key, String value) {
        try {
            if (key.endsWith("Id") || key.equals("ids") || key.equals("knowledgePointIds")) {
                if (!(key.equals("parentId") && value.equals("root")) && !(key.equals("courseId") && value.equals("unassigned"))) UUID.fromString(value);
            }
            if (Set.of("onlyFree", "standalone", "active", "includeInactive", "flagged").contains(key)
                    && !Set.of("true", "false").contains(value)) throw invalid();
            if (key.equals("band")) {
                var band = new BigDecimal(value);
                if (band.signum() < 0 || band.compareTo(BigDecimal.valueOf(9)) > 0
                        || band.multiply(BigDecimal.TWO).stripTrailingZeros().scale() > 0) throw invalid();
            }
            Set<String> choices = switch (key) {
                case "skill" -> Set.of("READING", "LISTENING", "WRITING", "SPEAKING", "ALL");
                case "cefrLevel" -> Set.of("A1", "A2", "B1", "B2", "C1", "C2", "NONE");
                case "purpose" -> Set.of("LEARNING", "EXAM", "PLACEMENT");
                case "type", "excludeType" -> Set.of("MOCK_TEST", "PLACEMENT_TEST", "PRACTICE_SET", "PRACTICE_TEST", "LESSON", "TOPIC_TEST", "COURSE_TEST");
                case "accessLevel" -> Set.of("FREE", "PREMIUM");
                case "reviewStatus" -> Set.of("DRAFT", "APPROVED");
                case "coverage" -> Set.of("ALL", "SUFFICIENT", "SHORTAGE");
                case "direction" -> Set.of("BOTH", "PREREQUISITES", "DEPENDENTS");
                case "issue" -> resource == Resource.KNOWLEDGE_POINTS
                        ? Set.of("ISOLATED", "MISSING_METADATA", "LEVEL_VIOLATION", "NO_QUESTION")
                        : Set.of("ISOLATED", "MISSING_METADATA", "LEVEL_VIOLATION");
                case "scope" -> Set.of("FULL", "PART", "LIBRARY", "CHECKPOINT");
                case "placementPool" -> Set.of("BAND_0_3", "BAND_3_5", "BAND_5_9");
                case "task" -> Set.of("TASK_1", "TASK_2", "SPEAKING");
                case "partNo" -> Set.of("1", "2", "3", "4");
                case "category" -> Set.of("GRAMMAR", "VOCABULARY", "COHERENCE", "TASK", "READING_STRATEGY", "LISTENING_STRATEGY", "SPELLING_NUMBER", "PRONUNCIATION");
                case "kind" -> resource == Resource.AI_DRAFTS ? Set.of("QUESTIONS", "COURSE", "PRACTICE_SET", "SECTION_QUESTIONS")
                        : resource == Resource.CURRICULUM ? Set.of("COURSE", "TOPIC", "LESSON")
                        : Set.of("GRAMMAR", "VOCABULARY", "STRATEGY", "PRONUNCIATION");
                case "status" -> switch (resource) {
                    case AI_DRAFTS -> Set.of("QUEUED", "GENERATING", "READY", "FAILED", "APPROVED", "REJECTED", "EXPIRED");
                    case RUBRICS, RUBRIC_VERSIONS -> Set.of("DRAFT", "ACTIVE", "RETIRED");
                    case QUESTIONS, PACKAGES, LESSONS -> Set.of("DRAFT", "PUBLISHED", "ARCHIVED");
                    case CURRICULUM -> Set.of("ACTIVE", "INACTIVE", "DRAFT", "PUBLISHED", "ARCHIVED");
                    default -> Set.of("ACTIVE", "INACTIVE");
                };
                default -> Set.of();
            };
            if (!choices.isEmpty() && !choices.contains(value)) throw invalid();
        } catch (IllegalArgumentException ex) { throw invalid(); }
    }
    private static InvalidSearchException invalid() {
        return new InvalidSearchException("INVALID_FILTER", "Bộ lọc tìm kiếm không hợp lệ. Vui lòng kiểm tra lại.");
    }
}
