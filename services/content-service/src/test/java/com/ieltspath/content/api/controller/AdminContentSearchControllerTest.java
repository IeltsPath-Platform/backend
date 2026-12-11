package com.ieltspath.content.api.controller;

import com.ieltspath.commonsecurity.config.CommonSecurityAutoConfiguration;
import com.ieltspath.commonsecurity.currentuser.CurrentUserProvider;
import com.ieltspath.content.application.port.AdminContentSearchReader;
import com.ieltspath.content.application.usecase.SearchAdminContentUseCase;
import com.ieltspath.content.domain.vo.MediaReferencePolicy;
import com.ieltspath.content.infrastructure.config.ContentSearchConfiguration;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import java.util.*;
import java.util.stream.Collectors;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(controllers=AdminContentSearchController.class,properties="spring.cloud.config.enabled=false")
@Import({CommonSecurityAutoConfiguration.class,SearchAdminContentUseCase.class,ContentSearchConfiguration.class,AdminContentSearchControllerTest.LegacyDetailRoutes.class})
class AdminContentSearchControllerTest {
    @org.springframework.web.bind.annotation.RestController
    static class LegacyDetailRoutes {
        @org.springframework.web.bind.annotation.GetMapping({"/api/content/admin/questions/{id}", "/api/content/admin/packages/{id}", "/api/content/admin/ai-drafts/{id}"})
        String detail(@org.springframework.web.bind.annotation.PathVariable UUID id) { return id.toString(); }
    }
    @Test @WithMockUser(roles="CONTENT_AUTHOR") void searchRoutesWinOverLegacyDetailRoutes() throws Exception {
        for (String resource:List.of("questions","packages","ai-drafts"))
            mvc.perform(get("/api/content/admin/"+resource+"/search")).andExpect(status().isOk())
                    .andExpect(handler().handlerType(AdminContentSearchController.class));
    }
    @DynamicPropertySource static void auth(DynamicPropertyRegistry registry) {
        registry.add("app.auth.internal-jwt-secret",()->Base64.getEncoder().encodeToString(new byte[32]));
        registry.add("app.auth.internal-jwt-issuer",()->"urn:code-base:api-gateway");
    }
    @Autowired MockMvc mvc;
    @MockitoBean AdminContentSearchReader reader;
    @MockitoBean CurrentUserProvider currentUser;
    @MockitoBean MediaReferencePolicy media;
    @BeforeEach void setup() {
        when(currentUser.requireUserId()).thenReturn(UUID.fromString("05c209a2-2f71-4ca8-9102-18f04ec57a39"));
        when(currentUser.requireRoles()).thenAnswer(invocation->SecurityContextHolder.getContext().getAuthentication()
                .getAuthorities().stream().map(authority->authority.getAuthority().replace("ROLE_","")).collect(Collectors.toSet()));
        when(reader.search(any())).thenReturn(new AdminContentSearchReader.Result(List.of(),0L));
    }
    @Test void unauthenticatedRequestsAreRejected() throws Exception {
        mvc.perform(get("/api/content/admin/questions/search")).andExpect(status().isUnauthorized());
        verifyNoInteractions(reader);
    }
    @Test @WithMockUser(roles="CUSTOMER") void learnersCannotReadAuthorCatalogs() throws Exception {
        mvc.perform(get("/api/content/admin/questions/search")).andExpect(status().isForbidden());
        verifyNoInteractions(reader);
    }
    @Test @WithMockUser(roles="ADMIN") void administratorRoleDoesNotImplyAuthorAccess() throws Exception {
        mvc.perform(get("/api/content/admin/courses/search")).andExpect(status().isForbidden());
        verifyNoInteractions(reader);
    }
    @Test @WithMockUser(roles="EXAMINER") void examinerScopeIsEnforcedAtEveryResource() throws Exception {
        mvc.perform(get("/api/content/admin/courses/search")).andExpect(status().isOk());
        mvc.perform(get("/api/content/admin/error-types/search").param("skill","WRITING").param("active","true")).andExpect(status().isOk());
        mvc.perform(get("/api/content/admin/questions/search")).andExpect(status().isForbidden());
        mvc.perform(get("/api/content/admin/topics/search")).andExpect(status().isForbidden());
        mvc.perform(get("/api/content/admin/rubrics/versions/search")).andExpect(status().isForbidden());
        mvc.perform(get("/api/content/admin/packages/summary")).andExpect(status().isForbidden());
        verify(reader,times(2)).search(any());
    }
    @Test @WithMockUser(roles="CONTENT_AUTHOR") void responseUsesApprovedCursorEnvelopeAndRejectsBadInput() throws Exception {
        mvc.perform(get("/api/content/admin/questions/search").param("includeTotal","true").param("size","1"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.content").isArray())
                .andExpect(jsonPath("$.size").value(1)).andExpect(jsonPath("$.hasMore").value(false))
                .andExpect(jsonPath("$.totalElements").value(0));
        for(String size:List.of("0","51","abc"))
            mvc.perform(get("/api/content/admin/questions/search").param("size",size)).andExpect(status().isBadRequest()).andExpect(jsonPath("$.details.code").exists());
        mvc.perform(get("/api/content/admin/questions/search").param("includeTotal","yes")).andExpect(status().isBadRequest());
        mvc.perform(get("/api/content/admin/questions/search").param("q","one","two")).andExpect(status().isBadRequest());
        mvc.perform(get("/api/content/admin/questions/search").param("cursor","tampered")).andExpect(status().isBadRequest()).andExpect(jsonPath("$.details.code").exists());
        mvc.perform(get("/api/content/admin/questions/search").param("skill","INVALID")).andExpect(status().isBadRequest());
        mvc.perform(get("/api/content/admin/questions/search").param("sort","arbitrarySql")).andExpect(status().isBadRequest());
        verify(reader,times(1)).search(any());
    }
}
