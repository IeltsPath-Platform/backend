package com.ieltspath.user.api.controller;

import com.ieltspath.commonsecurity.config.CommonSecurityAutoConfiguration;
import com.ieltspath.user.application.port.*;
import com.ieltspath.user.application.usecase.*;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.ImportAutoConfiguration;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.web.servlet.MockMvc;
import java.nio.charset.StandardCharsets;
import java.util.*;
import static org.mockito.Mockito.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(controllers={UserSearchController.class,StaffDirectoryController.class},properties={
        "spring.cloud.config.enabled=false","app.auth.internal-jwt-issuer=urn:test",
        "app.auth.internal-jwt-secret=ZmVkY2JhOTg3NjU0MzIxMGZlZGNiYTk4NzY1NDMyMTA="})
@ImportAutoConfiguration(CommonSecurityAutoConfiguration.class)
@Import({SearchUsersUseCase.class,LookupStaffDirectoryUseCase.class})
class AdminDirectorySearchSecurityTest {
    @Autowired MockMvc mvc;
    @MockBean UserSearchReader users;
    @MockBean StaffDirectoryReader directory;
    private static final UUID USER=UUID.randomUUID();
    private static final String LOOKUP="/internal/users/staff-directory/v1/lookup";
    private static org.springframework.test.web.servlet.request.RequestPostProcessor token(UUID id,String role){
        return jwt().jwt(j->j.subject(id.toString()).claim("roles",List.of(role))).authorities(new SimpleGrantedAuthority("ROLE_"+role));
    }
    @Test void directoryOnlyAcceptsAssessmentIdentityAndCustomerScope() throws Exception {
        UUID assessment=UUID.nameUUIDFromBytes("assessment-service".getBytes(StandardCharsets.UTF_8));
        String body="{\"userIds\":[\""+USER+"\"]}";
        when(directory.findByIds(List.of(USER))).thenReturn(List.of());
        mvc.perform(post(LOOKUP).with(token(assessment,"CUSTOMER")).contentType(MediaType.APPLICATION_JSON).content(body)).andExpect(status().isOk());
        mvc.perform(post(LOOKUP).with(token(USER,"CUSTOMER")).contentType(MediaType.APPLICATION_JSON).content(body)).andExpect(status().isForbidden());
        mvc.perform(post(LOOKUP).with(token(assessment,"ADMIN")).contentType(MediaType.APPLICATION_JSON).content(body)).andExpect(status().isForbidden());
        verify(directory,times(1)).findByIds(List.of(USER));
    }
    @Test void boundedDirectoryRejectsOversizedAndNullIds() throws Exception {
        UUID assessment=UUID.nameUUIDFromBytes("assessment-service".getBytes(StandardCharsets.UTF_8));
        String ids=String.join(",",Collections.nCopies(51,"\""+USER+"\""));
        mvc.perform(post(LOOKUP).with(token(assessment,"CUSTOMER")).contentType(MediaType.APPLICATION_JSON).content("{\"userIds\":["+ids+"]}")).andExpect(status().isBadRequest());
        mvc.perform(post(LOOKUP).with(token(assessment,"CUSTOMER")).contentType(MediaType.APPLICATION_JSON).content("{\"userIds\":[null]}")).andExpect(status().isBadRequest());
        verifyNoInteractions(directory);
    }
    @Test void userAndLearnerSearchKeepSeparateRoleGates() throws Exception {
        mvc.perform(get("/api/users/admin/users/search")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/users/admin/users/search").with(token(USER,"STAFF_MANAGER"))).andExpect(status().isForbidden());
        mvc.perform(get("/api/users/learners/search").with(token(USER,"ADMIN"))).andExpect(status().isForbidden());
        mvc.perform(get("/api/users/admin/users/"+USER+"/auth-events/search").with(token(USER,"CUSTOMER"))).andExpect(status().isForbidden());
        verifyNoInteractions(users);
    }
    @Test void invalidSizeAndFilterReturnVietnamese400BeforeReading() throws Exception {
        mvc.perform(get("/api/users/admin/users/search").with(token(USER,"ADMIN")).param("size","51")).andExpect(status().isBadRequest()).andExpect(jsonPath("$.message").isNotEmpty());
        mvc.perform(get("/api/users/admin/users/search").with(token(USER,"ADMIN")).param("role","ROOT")).andExpect(status().isBadRequest()).andExpect(jsonPath("$.message").value("Vai trò hoặc trạng thái tài khoản không hợp lệ."));
        verifyNoInteractions(users);
    }
}
