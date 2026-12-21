package com.ieltspath.content.infrastructure.persistence.adapter;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.ieltspath.content.application.port.AdminContentSearchReader.Resource;
import com.ieltspath.content.application.usecase.SearchAdminContentUseCase;
import com.ieltspath.search.*;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.jdbc.datasource.SingleConnectionDataSource;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import java.sql.Connection;
import java.util.*;
import static org.assertj.core.api.Assertions.*;

@Testcontainers(disabledWithoutDocker = true)
class AdminContentSearchIntegrationTest {
    @Container static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:15-alpine");
    static final UUID AUTHOR = UUID.randomUUID();
    static final Set<String> ROLES = Set.of("CONTENT_AUTHOR");
    Connection connection;
    JdbcTemplate sql;
    SearchAdminContentUseCase search;
    @BeforeAll static void migrate() {
        Flyway.configure().dataSource(POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword())
                .locations("classpath:db/migration").load().migrate();
    }
    @BeforeEach void setup() throws Exception {
        connection = java.sql.DriverManager.getConnection(POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword());
        connection.setAutoCommit(false);
        var source = new SingleConnectionDataSource(connection, true);
        sql = new JdbcTemplate(source);
        byte[] key = new byte[32]; new java.security.SecureRandom().nextBytes(key);
        search = new SearchAdminContentUseCase(new JdbcAdminContentSearchReader(new NamedParameterJdbcTemplate(source), new ObjectMapper()),
                CursorCodec.fromSecret(Base64.getEncoder().encodeToString(key), "content-test"));
    }
    @AfterEach void rollback() throws Exception { connection.rollback(); connection.close(); }
    CursorPage<Map<String, Object>> page(Resource resource, String q, int size, String cursor, Map<String,List<String>> filters) {
        return search.search(resource, new SearchRequest(q,size,cursor,cursor==null,""), filters, AUTHOR, ROLES);
    }
    @Test void literalAccentSearchFiltersBeforeKeysetAndCountsAllMatches() {
        for (int i=0;i<67;i++) sql.update("INSERT INTO error_types(code,name,category,severity,fix_hint,review_status) VALUES (?,?, 'GRAMMAR',1,'Hint',?)",
                "SEARCH_"+String.format("%03d",i), i==66 ? "Đúng 100%_\\" : "Điểm thử", i%2==0 ? "APPROVED" : "DRAFT");
        var hit = page(Resource.ERROR_TYPES,"dung 100%_\\",20,null,Map.of());
        assertThat(hit.totalElements()).isEqualTo(1L);
        assertThat(hit.content().getFirst().get("code")).isEqualTo("SEARCH_066");
        var filters=Map.of("reviewStatus",List.of("APPROVED"));
        var first=page(Resource.ERROR_TYPES,"SEARCH_",7,null,filters);
        assertThat(first.totalElements()).isEqualTo(34L);
        Set<Object> ids=new HashSet<>(); var current=first;
        do {
            current.content().forEach(row -> assertThat(ids.add(row.get("id"))).isTrue());
            if (!current.hasMore()) break;
            current=page(Resource.ERROR_TYPES,"SEARCH_",7,current.nextCursor(),filters);
            assertThat(current.totalElements()).isNull();
        } while (true);
        assertThat(ids).hasSize(34);
        assertThat(current.nextCursor()).isNull();
        assertThatThrownBy(() -> page(Resource.ERROR_TYPES,"SEARCH_",7,first.nextCursor(),Map.of())).isInstanceOf(InvalidSearchException.class);
        assertThatThrownBy(() -> page(Resource.ERROR_TYPES,"SEARCH_",7,first.nextCursor()+"x",filters)).isInstanceOf(InvalidSearchException.class);
        assertThatThrownBy(() -> search.search(Resource.ERROR_TYPES,new SearchRequest("SEARCH_",7,first.nextCursor(),false,""),filters,UUID.randomUUID(),ROLES)).isInstanceOf(InvalidSearchException.class);
    }
    @Test void importRefIsBoundedAndOwnershipFiltersHaveExactTotals() {
        for(int i=0;i<63;i++) sql.update("INSERT INTO questions(code,question_type,skill,purpose,import_ref) VALUES (?,'MULTIPLE_CHOICE','READING','LEARNING',?)", "IMPS_"+i, "search-import-"+i);
        var first=page(Resource.QUESTIONS,"IMPS_",50,null,Map.of());
        assertThat(first.content()).hasSize(50); assertThat(first.totalElements()).isEqualTo(63L);
        assertThat(page(Resource.QUESTIONS,"IMPS_",50,first.nextCursor(),Map.of()).content()).hasSize(13);
        var imported=page(Resource.QUESTIONS,"",1,null,Map.of("importRef",List.of("search-import-62")));
        assertThat(imported.content()).hasSize(1); assertThat(imported.totalElements()).isEqualTo(1L);
        assertThat(imported.hasMore()).isFalse();
        assertThat(page(Resource.QUESTIONS,"",50,null,Map.of("importRef",List.of("search-import-62"),"onlyFree",List.of("true"))).totalElements()).isZero();
    }
    @Test void allReadModelsExecuteAndRejectInvalidBoundaries() {
        for (Resource resource: Resource.values()) {
            Map<String,List<String>> filter=switch(resource) {
                case RELATIONS -> Map.of("knowledgePointId",List.of(UUID.randomUUID().toString()));
                case COVERAGE_PACKAGES -> Map.of("knowledgePointCode",List.of("UNKNOWN"));
                default -> Map.of();
            };
            assertThat(page(resource,"",3,null,filter).content()).hasSizeLessThanOrEqualTo(3);
        }
        assertThat(search.summary(Resource.PACKAGES,new SearchRequest("",20,null,true,""),Map.of(),AUTHOR,ROLES)).containsKeys("skill","status","accessLevel");
        assertThatThrownBy(() -> page(Resource.PACKAGES,"",51,null,Map.of())).isInstanceOf(InvalidSearchException.class);
        assertThatThrownBy(() -> page(Resource.COURSES,"",20,null,Map.of("band",List.of("9.5")))).isInstanceOf(InvalidSearchException.class);
        assertThatThrownBy(() -> page(Resource.QUESTIONS,"",20,null,Map.of("skill",List.of("INVENTED")))).isInstanceOf(InvalidSearchException.class);
        assertThatThrownBy(() -> page(Resource.PACKAGES,"x".repeat(101),20,null,Map.of())).isInstanceOf(InvalidSearchException.class);
    }
    @Test void inactiveKnowledgePointsAndRelationsRemainAuthorOnly() {
        UUID topic=sql.queryForObject("SELECT id FROM topics LIMIT 1",UUID.class);
        UUID active=UUID.randomUUID(), inactive=UUID.randomUUID();
        sql.update("INSERT INTO knowledge_points(id,topic_id,code,name,kind,skill,status,learning_type) VALUES (?,?,'SEARCH_ACTIVE','Active','STRATEGY','WRITING','ACTIVE','PROCEDURE'),(?,?,'SEARCH_INACTIVE','Inactive','STRATEGY','WRITING','INACTIVE','PROCEDURE')",active,topic,inactive,topic);
        sql.update("INSERT INTO knowledge_point_prerequisites(knowledge_point_id,prerequisite_id) VALUES (?,?)",active,inactive);
        var request=new SearchRequest("SEARCH_",20,null,true,"");
        var author=search.search(Resource.KNOWLEDGE_POINTS,request,Map.of("includeInactive",List.of("true")),AUTHOR,ROLES);
        assertThat(author.totalElements()).isEqualTo(2L);
        var examiner=search.search(Resource.KNOWLEDGE_POINTS,request,Map.of("includeInactive",List.of("true")),AUTHOR,Set.of("EXAMINER"));
        assertThat(examiner.totalElements()).isEqualTo(1L);
        var relations=search.search(Resource.RELATIONS,new SearchRequest("",20,null,true,""),Map.of("knowledgePointId",List.of(active.toString()),"includeInactive",List.of("true")),AUTHOR,Set.of("EXAMINER"));
        assertThat(relations.content()).isEmpty();
        assertThatThrownBy(() -> search.search(Resource.AI_DRAFTS,request,Map.of(),AUTHOR,Set.of("EXAMINER"))).isInstanceOf(org.springframework.security.access.AccessDeniedException.class);
        assertThatThrownBy(() -> search.search(Resource.COURSES,request,Map.of(),AUTHOR,Set.of("CUSTOMER"))).isInstanceOf(org.springframework.security.access.AccessDeniedException.class);
    }

    @Test void knowledgePointsAreFilteredByEachIssueAlone() {
        UUID topic=UUID.randomUUID(), base=UUID.randomUUID(), goal=UUID.randomUUID(), bare=UUID.randomUUID();
        sql.update("INSERT INTO topics(id,code,name,sort_order,status) VALUES (?,'ISSUE_TOPIC','Issues',9100,'ACTIVE')",topic);
        sql.update("INSERT INTO knowledge_points(id,topic_id,code,name,kind,skill,status,learning_type,cefr_level,can_do) VALUES"
                + " (?,?,'ISSUE_BASE','Base','STRATEGY','READING','ACTIVE','PROCEDURE','B2','Do it'),"
                + " (?,?,'ISSUE_GOAL','Goal','STRATEGY','READING','ACTIVE','PROCEDURE','B1','Do it'),"
                + " (?,?,'ISSUE_BARE','Bare','STRATEGY','READING','ACTIVE','PROCEDURE',NULL,NULL)",base,topic,goal,topic,bare,topic);
        sql.update("INSERT INTO knowledge_point_prerequisites(knowledge_point_id,prerequisite_id) VALUES (?,?)",goal,base);
        UUID question=UUID.randomUUID(), version=UUID.randomUUID();
        sql.update("INSERT INTO questions(id,code,question_type,skill,purpose) VALUES (?,'ISSUE_Q','MULTIPLE_CHOICE','READING','LEARNING')",question);
        sql.update("INSERT INTO question_versions(id,question_id,version_number,stem,status) VALUES (?,?,1,'Stem','PUBLISHED')",version,question);
        sql.update("INSERT INTO question_knowledge_points(question_version_id,knowledge_point_id) VALUES (?,?)",version,base);

        assertThat(codesWith("ISOLATED")).containsExactly("ISSUE_BARE");
        assertThat(codesWith("MISSING_METADATA")).containsExactly("ISSUE_BARE");
        assertThat(codesWith("LEVEL_VIOLATION")).containsExactly("ISSUE_GOAL");
        assertThat(codesWith("NO_QUESTION")).containsExactly("ISSUE_BARE","ISSUE_GOAL");
        assertThat(codesWith("LEVEL_VIOLATION","MISSING_METADATA")).containsExactly("ISSUE_BARE","ISSUE_GOAL");
        assertThatThrownBy(() -> codesWith("OTHER")).isInstanceOf(InvalidSearchException.class);
        assertThatThrownBy(() -> page(Resource.HEALTH,"",20,null,Map.of("issue",List.of("NO_QUESTION")))).isInstanceOf(InvalidSearchException.class);
    }
    private List<Object> codesWith(String... issues) {
        return page(Resource.KNOWLEDGE_POINTS,"ISSUE_",20,null,Map.of("issue",List.of(issues))).content().stream().map(row -> row.get("code")).toList();
    }
    @Test void writingCoverageCountsDistinctPublishedShortPromptsAndKeepsCompleteEvidenceOnPackageSearch() {
        UUID topic=sql.queryForObject("SELECT id FROM topics LIMIT 1",UUID.class);
        for (String code:List.of("COV_GOOD","COV_ZERO"))
            sql.update("INSERT INTO knowledge_points(topic_id,code,name,kind,skill,status,learning_type,cefr_level) VALUES (?,?,'Coverage','STRATEGY','WRITING','ACTIVE','PROCEDURE','B1')",topic,code);
        UUID one=writingQuestion("SHORT","COV_GOOD","COV_LEGACY");
        UUID two=writingQuestion("SHORT","COV_GOOD");
        UUID three=writingQuestion("SHORT","COV_GOOD");
        writingPackage("COV_A", "PUBLISHED", List.of(one,two), false);
        writingPackage("COV_B", "PUBLISHED", List.of(one,three), false);
        writingPackage("COV_LONG", "PUBLISHED", List.of(writingQuestion("TASK_2","COV_ZERO")), false);
        writingPackage("COV_DRAFT", "DRAFT", List.of(writingQuestion("SHORT","COV_ZERO")), false);
        writingPackage("COV_MIXED", "PUBLISHED", List.of(writingQuestion("SHORT","COV_ZERO")), true);
        for(int i=0;i<53;i++) writingPackage("COV_PAGE_"+i,"PUBLISHED",List.of(one),false);
        var rows=page(Resource.WRITING_COVERAGE,"COV_",20,null,Map.of());
        assertThat(rows.totalElements()).isEqualTo(3L);
        var good=rows.content().stream().filter(row->row.get("code").equals("COV_GOOD")).findFirst().orElseThrow();
        assertThat(((Number)good.get("promptCount")).longValue()).isEqualTo(3);
        assertThat(((Number)good.get("packageCount")).longValue()).isEqualTo(55);
        assertThat(good.get("short")).isEqualTo(false);
        var zero=rows.content().stream().filter(row->row.get("code").equals("COV_ZERO")).findFirst().orElseThrow();
        assertThat(((Number)zero.get("promptCount")).longValue()).isZero();
        var legacy=rows.content().stream().filter(row->row.get("code").equals("COV_LEGACY")).findFirst().orElseThrow();
        assertThat(legacy.get("name")).isNull();
        var packageSearch=page(Resource.WRITING_COVERAGE,"COV_PAGE_52",20,null,Map.of("coverage",List.of("SUFFICIENT")));
        assertThat(packageSearch.totalElements()).isEqualTo(1L);
        assertThat(((Number)packageSearch.content().getFirst().get("promptCount")).longValue()).isEqualTo(3);
        var counts=search.summary(Resource.WRITING_COVERAGE,new SearchRequest("COV_",20,null,true,""),Map.of("coverage",List.of("SHORTAGE")),AUTHOR,ROLES);
        assertThat(counts.get("coverage")).containsEntry("ALL",3L).containsEntry("SUFFICIENT",1L).containsEntry("SHORTAGE",2L);
        var packages=page(Resource.COVERAGE_PACKAGES,"",50,null,Map.of("knowledgePointCode",List.of("COV_GOOD")));
        assertThat(packages.totalElements()).isEqualTo(55L); assertThat(packages.content()).hasSize(50);
        assertThat(page(Resource.COVERAGE_PACKAGES,"",50,packages.nextCursor(),Map.of("knowledgePointCode",List.of("COV_GOOD"))).content()).hasSize(5);
        // Legacy rows have a null name, and two active rows share a name: both must traverse exactly once.
        Set<Object> codes=new HashSet<>(); String cursor=null;
        do {
            var next=search.search(Resource.WRITING_COVERAGE,new SearchRequest("COV_",1,cursor,cursor==null,"NAME_ASC"),Map.of(),AUTHOR,ROLES);
            next.content().forEach(row->assertThat(codes.add(row.get("code"))).isTrue());
            cursor=next.nextCursor();
        } while(cursor!=null);
        assertThat(codes).containsExactlyInAnyOrder("COV_GOOD","COV_ZERO","COV_LEGACY");
    }

    @Test void descendingDuplicateSortKeysRemainStableAndInvalidScalarFiltersFail() {
        for(int i=0;i<54;i++) sql.update("INSERT INTO error_types(code,name,category,severity,fix_hint,review_status) VALUES (?, 'Same name', 'GRAMMAR',1,'Hint','DRAFT')","TIE_"+i);
        Set<Object> ids=new HashSet<>(); String cursor=null;
        do {
            var next=search.search(Resource.ERROR_TYPES,new SearchRequest("TIE_",9,cursor,cursor==null,"NAME_DESC"),Map.of(),AUTHOR,ROLES);
            next.content().forEach(row->assertThat(ids.add(row.get("id"))).isTrue());
            cursor=next.nextCursor();
        } while(cursor!=null);
        assertThat(ids).hasSize(54);
        assertThatThrownBy(()->page(Resource.PACKAGES,"",20,null,Map.of("standalone",List.of("true","false")))).isInstanceOf(InvalidSearchException.class);
        assertThatThrownBy(()->page(Resource.COURSES,"",20,null,Map.of("courseId",List.of("unassigned")))).isInstanceOf(InvalidSearchException.class);
        assertThat(page(Resource.COURSES,"",20,null,Map.of("band",List.of("0","1"))).content()).allSatisfy(row->assertThat(((Number)row.get("bandLevel")).doubleValue()).isIn(0d,1d));
    }


    @Test void unopenedCurriculumBranchesAndLargeRelationSetsRemainSearchable() {
        UUID course=sql.queryForObject("SELECT id FROM courses LIMIT 1",UUID.class);
        UUID root=UUID.randomUUID(), last=null;
        sql.update("INSERT INTO topics(id,course_id,code,name,skill) VALUES (?,?,'CTX_ROOT','Root','WRITING')",root,course);
        for(int i=0;i<61;i++) {
            last=UUID.randomUUID();
            sql.update("INSERT INTO topics(id,course_id,parent_topic_id,code,name,skill) VALUES (?,?,?,? ,?,'WRITING')",
                    last,course,root,"CTX_TOPIC_"+i,i==60?"Đích nhánh chưa mở":"Child");
        }
        var branch=page(Resource.CURRICULUM,"dich nhanh chua mo",20,null,Map.of("courseId",List.of(course.toString()),"kind",List.of("TOPIC")));
        assertThat(branch.totalElements()).isEqualTo(1L);
        assertThat((List<?>)branch.content().getFirst().get("breadcrumb")).hasSize(3);
        UUID point=UUID.randomUUID();
        sql.update("INSERT INTO knowledge_points(id,topic_id,code,name,kind,skill,status,learning_type) VALUES (?,?,'CTX_KP_ROOT','Root','STRATEGY','WRITING','ACTIVE','PROCEDURE')",point,last);
        for(int i=0;i<61;i++) {
            UUID prerequisite=UUID.randomUUID();
            sql.update("INSERT INTO knowledge_points(id,topic_id,code,name,kind,skill,status,learning_type) VALUES (?, ?,?,'Prerequisite','STRATEGY','WRITING','ACTIVE','PROCEDURE')",prerequisite,last,"CTX_KP_"+i);
            sql.update("INSERT INTO knowledge_point_prerequisites(knowledge_point_id,prerequisite_id) VALUES (?,?)",point,prerequisite);
        }
        var filters=Map.of("knowledgePointIds",List.of(point.toString()));
        var edges=page(Resource.CONTEXT,"",50,null,filters);
        assertThat(edges.totalElements()).isEqualTo(61L); assertThat(edges.content()).hasSize(50);
        assertThat(((Map<?,?>)edges.content().getFirst().get("fromNode")).containsKey("cefrLevel")).isTrue();
        assertThat(page(Resource.CONTEXT,"",50,edges.nextCursor(),filters).content()).hasSize(11);
        var relation=page(Resource.RELATIONS,"CTX_KP_60",20,null,Map.of("knowledgePointId",List.of(point.toString()),"direction",List.of("PREREQUISITES")));
        assertThat(relation.totalElements()).isEqualTo(1L);
    }


    @Test void examinerErrorPickerAppliesActiveSkillAndSelectedCodeScopeWithoutExposingModelFields() {
        for(int i=0;i<67;i++)
            sql.update("INSERT INTO error_types(code,name,category,severity,fix_hint,status,review_status,model_definition) VALUES (?,?,'GRAMMAR',1,'Hint','ACTIVE','DRAFT','Internal model instruction')",
                    "ESEARCH_"+i,"Error "+i);
        sql.update("INSERT INTO error_types(code,name,category,severity,fix_hint,status,review_status) VALUES ('SPK_ESEARCH','Speaking','GRAMMAR',1,'Hint','ACTIVE','DRAFT'),('ESEARCH_READING','Reading','READING_STRATEGY',1,'Hint','ACTIVE','DRAFT'),('ESEARCH_HIDDEN','Hidden','GRAMMAR',1,'Hint','INACTIVE','DRAFT')");
        var roles=Set.of("EXAMINER");
        var filters=Map.of("skill",List.of("WRITING"),"active",List.of("true"));
        var first=search.search(Resource.ERROR_TYPES,new SearchRequest("ESEARCH",50,null,true,"CODE_ASC"),filters,AUTHOR,roles);
        assertThat(first.totalElements()).isEqualTo(67L); assertThat(first.content()).hasSize(50);
        assertThat(first.content().getFirst()).doesNotContainKeys("modelDefinition","modelSelectable","writingTasks","trapKnowledgePointId");
        var next=search.search(Resource.ERROR_TYPES,new SearchRequest("ESEARCH",50,first.nextCursor(),false,"CODE_ASC"),filters,AUTHOR,roles);
        assertThat(next.content()).hasSize(17);
        assertThat(search.search(Resource.ERROR_TYPES,new SearchRequest("ESEARCH",20,null,true,""),
                Map.of("skill",List.of("SPEAKING")),AUTHOR,roles).totalElements()).isEqualTo(1L);
        assertThat(search.search(Resource.ERROR_TYPES,new SearchRequest("",20,null,true,""),
                Map.of("skill",List.of("WRITING"),"codes",List.of("ESEARCH_66","SPK_ESEARCH")),AUTHOR,roles).totalElements()).isEqualTo(1L);
        assertThat(search.search(Resource.ERROR_TYPES,new SearchRequest("ESEARCH",20,null,true,""),
                Map.of("status",List.of("INACTIVE")),AUTHOR,roles).content()).isEmpty();
        assertThatThrownBy(()->search.search(Resource.ERROR_TYPES,new SearchRequest("ESEARCH",50,first.nextCursor(),false,"CODE_ASC"),
                filters,AUTHOR,ROLES)).isInstanceOf(InvalidSearchException.class);
    }

    private UUID writingQuestion(String task, String... codes) {
        UUID question=UUID.randomUUID(),version=UUID.randomUUID();
        sql.update("INSERT INTO questions(id,code,question_type,skill,purpose) VALUES (?,?,'ESSAY','WRITING','LEARNING')",question,"COV_Q_"+question.toString().replace("-",""));
        String checklist=Arrays.stream(codes).map(code->"{\"knowledgePointCode\":\" "+code+" \"}").collect(java.util.stream.Collectors.joining(","));
        sql.update("INSERT INTO question_versions(id,question_id,version_number,stem,status,answer_spec) VALUES (?,?,1,'Writing','DRAFT',?::jsonb)",
                version,question,"{\"type\":\"ESSAY\",\"task\":\""+task+"\",\"checklist\":["+checklist+"]}");
        sql.update("UPDATE question_versions SET status='PUBLISHED' WHERE id=?",version);
        sql.update("UPDATE questions SET current_published_version_id=?,status='PUBLISHED' WHERE id=?",version,question);
        return version;
    }
    private void writingPackage(String code,String status,List<UUID> questions,boolean mixed) {
        UUID pkg=UUID.randomUUID(),version=UUID.randomUUID(),section=UUID.randomUUID();
        sql.update("INSERT INTO content_packages(id,code,title,package_type) VALUES (?,?,'Coverage package','PRACTICE_SET')",pkg,code);
        sql.update("INSERT INTO content_package_versions(id,package_id,version_number,status) VALUES (?,?,1,'DRAFT')",version,pkg);
        sql.update("INSERT INTO content_sections(id,package_version_id,title,skill,sort_order) VALUES (?,?,'Writing','WRITING',1)",section,version);
        for(int i=0;i<questions.size();i++) sql.update("INSERT INTO section_questions(section_id,question_version_id,sort_order) VALUES (?,?,?)",section,questions.get(i),i+1);
        if(mixed)sql.update("INSERT INTO content_sections(package_version_id,title,skill,sort_order) VALUES (?,'Reading','READING',2)",version);
        if(status.equals("PUBLISHED")){
            sql.update("UPDATE content_package_versions SET status='PUBLISHED' WHERE id=?",version);
            sql.update("UPDATE content_packages SET status='PUBLISHED',current_published_version_id=? WHERE id=?",version,pkg);
        }
    }
    @Test void javaAndDatabaseFoldingAgreeForVietnameseAndLiteralWildcards() {
        for(String value: List.of(" ĐẶNG Văn Đỗ ","Đặng", "%_\\", "CÀ PHÊ", "\t\u2003A\u1ab0\u2003", "Z\u20dd"))
            assertThat(sql.queryForObject("SELECT admin_search_fold(?)",String.class,value)).isEqualTo(SearchText.fold(value));
    }
}
