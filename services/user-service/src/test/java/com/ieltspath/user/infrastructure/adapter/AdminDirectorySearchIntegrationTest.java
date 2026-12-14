package com.ieltspath.user.infrastructure.adapter;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.ieltspath.search.*;
import com.ieltspath.user.infrastructure.persistence.repository.UserJpaRepository;
import com.ieltspath.user.infrastructure.persistence.mapper.UserMapper;
import com.ieltspath.user.infrastructure.persistence.entity.UserJpaEntity;
import com.ieltspath.user.domain.aggregate.User;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.*;
import java.util.*;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.mockito.ArgumentMatchers.*;

@Testcontainers(disabledWithoutDocker=true)
class AdminDirectorySearchIntegrationTest {
    @Container static final PostgreSQLContainer<?> DB=new PostgreSQLContainer<>("postgres:15-alpine");
    static JdbcTemplate jdbc;
    static JdbcUserSearchReader search;
    static JdbcStaffDirectoryReader directory;
    @BeforeAll static void setup(){
        var ds=new DriverManagerDataSource(DB.getJdbcUrl(),DB.getUsername(),DB.getPassword());
        Flyway.configure().dataSource(ds).locations("classpath:db/migration").load().migrate();
        jdbc=new JdbcTemplate(ds);var named=new NamedParameterJdbcTemplate(ds);
        var repo=mock(UserJpaRepository.class);var mapper=mock(UserMapper.class);
        when(repo.findAllWithRolesByIdIn(any())).thenAnswer(call->{List<UUID> ids=call.getArgument(0);return ids.stream().map(id->{var entity=new UserJpaEntity();entity.setId(id);return entity;}).toList();});
        when(mapper.toDomain(any())).thenAnswer(call->{UserJpaEntity row=call.getArgument(0);var user=mock(User.class);when(user.getId()).thenReturn(row.getId());return user;});
        search=new JdbcUserSearchReader(new JdbcCursorQuery(named,CursorCodec.fromSecret("test-only-strong-cursor-secret-0123456789","user")),repo,mapper,new ObjectMapper(),named);
        directory=new JdbcStaffDirectoryReader(named);
    }
    @BeforeEach void clean(){jdbc.update("DELETE FROM users");jdbc.update("DELETE FROM staff_directory");jdbc.update("DELETE FROM outbox_events");jdbc.update("DELETE FROM auth_audit_events");}
    @Test void directoryVersionTracksProfileRoleHistoryAndDeletion(){
        UUID id=user("Nguyễn Anh","EXAMINER");
        assertThat(directory.findByIds(List.of(id)).getFirst().revision()).isEqualTo(1);
        jdbc.update("UPDATE users SET full_name='Tên mới' WHERE id=?",id);
        jdbc.update("INSERT INTO learner_profiles(user_id,display_name) VALUES (?, 'Hồ sơ giám khảo')",id);
        jdbc.update("DELETE FROM user_roles WHERE user_id=?",id);
        var named=directory.findByIds(List.of(id)).getFirst();assertThat(named.displayName()).isEqualTo("Hồ sơ giám khảo");assertThat(named.revision()).isEqualTo(3);
        jdbc.update("UPDATE users SET status='DELETED' WHERE id=?",id);
        var deleted=directory.findByIds(List.of(id)).getFirst();assertThat(deleted.deleted()).isTrue();assertThat(deleted.displayName()).isNull();assertThat(deleted.revision()).isEqualTo(4);
        new JdbcAccountDeletionCleanupAdapter(jdbc).anonymizeProfileAndDeleteIdentityData(id);
        assertThat(jdbc.queryForObject("SELECT count(*) FROM outbox_events WHERE aggregate_id=? AND event_type='user.staff-directory-changed.v1' AND payload::jsonb->>'deleted'='true'",Integer.class,id)).isEqualTo(1);
        assertThat(jdbc.queryForObject("SELECT count(*) FROM outbox_events WHERE aggregate_id=? AND payload::jsonb->>'displayName' IS NOT NULL",Integer.class,id)).isZero();
    }
    @Test void usersFilterBeforeCursorAndLiteralUnicodeSearch(){
        var a=user("Đặng An","EXAMINER");var b=user("Đặng Bình","EXAMINER");user("Đặng Chi","CUSTOMER");
        var first=search.users(q("dang",1,null,"NAME_ASC"),"ADMIN:one","EXAMINER",null,null);
        assertThat(first.totalElements()).isEqualTo(2);assertThat(first.content().getFirst().getId()).isEqualTo(a);assertThat(first.hasMore()).isTrue();
        user("Đặng A","EXAMINER");
        var next=search.users(q("dang",1,first.nextCursor(),"NAME_ASC"),"ADMIN:one","EXAMINER",null,null);
        assertThat(next.content().getFirst().getId()).isEqualTo(b);
        assertThatThrownBy(()->search.users(q("dang",1,first.nextCursor(),"NAME_ASC"),"ADMIN:two","EXAMINER",null,null)).isInstanceOf(InvalidSearchException.class);
        var literal=user("Tên 100%_\\ thật","CUSTOMER");user("Tên 100abc thật","CUSTOMER");
        assertThat(search.users(q("%_\\",20,null,"NAME_ASC"),"ADMIN:one",null,null,null).content()).extracting(User::getId).containsExactly(literal);
    }
    @Test void auditSearchDoesNotExposeOrProbeMaskedIpSuffixOrJsonDetail(){
        UUID id=user("Audit","CUSTOMER");UUID event=UUID.randomUUID();
        jdbc.update("INSERT INTO auth_audit_events(id,user_id,event_type,ip_address,correlation_id,detail) VALUES (?,?,'PASSWORD_CHANGED','192.168.10.73','request-abc','{\"hidden\":\"needle\"}'::jsonb)",event,id);
        assertThat(search.events(q("192.168.10",20,null,"CREATED_DESC"),"ADMIN:one",id,null,null,null).content().getFirst().ipAddress()).isEqualTo("192.168.10.*");
        assertThat(search.events(q(".73",20,null,"CREATED_DESC"),"ADMIN:one",id,null,null,null).totalElements()).isZero();
        assertThat(search.events(q("needle",20,null,"CREATED_DESC"),"ADMIN:one",id,null,null,null).content()).isEmpty();
    }
    @Test void loginAndSalesFiltersUseFullMatchingScope(){
        UUID id=user("Trần Vân","SALES_STAFF");user("Trần Zân","SALES_STAFF");user("Trần Khác","EXAMINER");
        jdbc.update("INSERT INTO login_history(user_id,success,ip_address,user_agent) VALUES (?,true,'127.0.0.1','Firefox')",id);
        jdbc.update("INSERT INTO login_history(user_id,success,failure_reason,user_agent) VALUES (?,false,'BAD_PASSWORD','Chrome')",id);
        assertThat(search.logins(q("fire",20,null,"CREATED_DESC"),"ADMIN:one",id,true,null,null).totalElements()).isEqualTo(1);
        var sales=search.sales(q("tran",1,null,"NAME_ASC"),"STAFF_MANAGER:one",true);
        assertThat(sales.totalElements()).isEqualTo(2);assertThat(sales.content().getFirst().id()).isEqualTo(id);
        assertThat(search.sales(q("tran",1,sales.nextCursor(),"NAME_ASC"),"STAFF_MANAGER:one",true).hasMore()).isFalse();
    }
    private static SearchRequest q(String q,int size,String cursor,String sort){return new SearchRequest(q,size,cursor,true,sort);}
    @Test void boundedSalesLookupOnlyReturnsRequestedSalesWithCurrentProfileName(){
        UUID sale=user("Sales account","SALES_STAFF"),customer=user("Customer","CUSTOMER");user("Other sale","SALES_STAFF");
        jdbc.update("INSERT INTO learner_profiles(user_id,display_name) VALUES (?, 'Tên hiển thị')",sale);
        var found=search.salesByIds(List.of(sale,customer,UUID.randomUUID()));
        assertThat(found).hasSize(1);assertThat(found.getFirst().id()).isEqualTo(sale);assertThat(found.getFirst().displayName()).isEqualTo("Tên hiển thị");
    }
    private static UUID user(String name,String role){UUID id=UUID.randomUUID();jdbc.update("INSERT INTO users(id,email,full_name,password_hash,status) VALUES (?,?,?,'test-only','ACTIVE')",id,id+"@test.invalid",name);jdbc.update("INSERT INTO user_roles(user_id,role_id) SELECT ?,id FROM roles WHERE name=?",id,role);return id;}
}
