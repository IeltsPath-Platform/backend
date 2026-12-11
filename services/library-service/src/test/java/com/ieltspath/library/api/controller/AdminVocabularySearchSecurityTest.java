package com.ieltspath.library.api.controller;
import com.ieltspath.commonsecurity.config.CommonSecurityAutoConfiguration;
import com.ieltspath.library.application.port.*;
import com.ieltspath.library.application.usecase.*;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.ImportAutoConfiguration;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.web.servlet.MockMvc;
import java.util.*;
import static org.mockito.Mockito.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(controllers={VocabularySearchController.class,VocabularySetOrderController.class},properties={"spring.cloud.config.enabled=false","app.auth.internal-jwt-issuer=urn:test","app.auth.internal-jwt-secret=ZmVkY2JhOTg3NjU0MzIxMGZlZGNiYTk4NzY1NDMyMTA="})
@ImportAutoConfiguration(CommonSecurityAutoConfiguration.class)
@Import({SearchAdminVocabularyUseCase.class,ReorderVocabularySetUseCase.class})
class AdminVocabularySearchSecurityTest {
    @Autowired MockMvc mvc;
    @MockBean VocabularySearchReader reader;
    @MockBean VocabularySetOrderStore order;
    private static org.springframework.test.web.servlet.request.RequestPostProcessor token(String role){return jwt().jwt(j->j.subject(UUID.randomUUID().toString()).claim("roles",List.of(role))).authorities(new SimpleGrantedAuthority("ROLE_"+role));}
    @Test void authorOnlySearchAndLookup() throws Exception {
        mvc.perform(get("/api/content/admin/vocabulary/items/search")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/content/admin/vocabulary/topics/search").with(token("CUSTOMER"))).andExpect(status().isForbidden());
        mvc.perform(post("/api/content/admin/vocabulary/items/lookup").with(token("ADMIN")).contentType(MediaType.APPLICATION_JSON).content("{\"ids\":[]}")).andExpect(status().isForbidden());
        verifyNoInteractions(reader);
    }
    @Test void invalidSizeAndFiltersReturnVietnamese400() throws Exception {
        mvc.perform(get("/api/content/admin/vocabulary/items/search").with(token("CONTENT_AUTHOR")).param("size","51")).andExpect(status().isBadRequest());
        mvc.perform(get("/api/content/admin/vocabulary/items/search").with(token("CONTENT_AUTHOR")).param("lang","other")).andExpect(status().isBadRequest()).andExpect(jsonPath("$.message").value("Ngôn ngữ tìm kiếm không hợp lệ."));
        verifyNoInteractions(reader);
    }
    @Test void lookupRejectsMoreThanFiftyAndNullIds() throws Exception {
        String ids=String.join(",",Collections.nCopies(51,"\""+UUID.randomUUID()+"\""));
        mvc.perform(post("/api/content/admin/vocabulary/topics/lookup").with(token("CONTENT_AUTHOR")).contentType(MediaType.APPLICATION_JSON).content("{\"ids\":["+ids+"]}")).andExpect(status().isBadRequest());
        mvc.perform(post("/api/content/admin/vocabulary/items/lookup").with(token("CONTENT_AUTHOR")).contentType(MediaType.APPLICATION_JSON).content("{\"ids\":[null]}")).andExpect(status().isBadRequest());
        verifyNoInteractions(reader);
    }
    @Test void partialReorderIsAuthorOnlyAndRejectsOversizedBody() throws Exception {
        String route="/api/content/admin/vocabulary/sets/"+UUID.randomUUID()+"/items/order";
        mvc.perform(put(route).with(token("CUSTOMER")).contentType(MediaType.APPLICATION_JSON).content("[]")).andExpect(status().isForbidden());
        String ids=String.join(",",Collections.nCopies(51,"\""+UUID.randomUUID()+"\""));
        mvc.perform(put(route).with(token("CONTENT_AUTHOR")).contentType(MediaType.APPLICATION_JSON).content("["+ids+"]")).andExpect(status().isBadRequest());
        verifyNoInteractions(order);
    }
}
