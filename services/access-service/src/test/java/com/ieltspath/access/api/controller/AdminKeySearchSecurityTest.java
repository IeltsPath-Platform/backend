package com.ieltspath.access.api.controller;
import com.ieltspath.access.application.port.*;
import com.ieltspath.access.application.usecase.SearchKeysUseCase;
import com.ieltspath.commonsecurity.config.CommonSecurityAutoConfiguration;
import com.ieltspath.search.CursorPage;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.ImportAutoConfiguration;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.web.servlet.MockMvc;
import java.util.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(controllers=KeySearchController.class,properties={"spring.cloud.config.enabled=false","app.auth.internal-jwt-issuer=urn:test","app.auth.internal-jwt-secret=ZmVkY2JhOTg3NjU0MzIxMGZlZGNiYTk4NzY1NDMyMTA="})
@ImportAutoConfiguration(CommonSecurityAutoConfiguration.class) @Import(SearchKeysUseCase.class)
class AdminKeySearchSecurityTest {
    @Autowired MockMvc mvc;
    @MockBean KeySearchReader reader;
    @MockBean SaleDirectory directory;
    private static final UUID SALE=UUID.randomUUID();
    private static org.springframework.test.web.servlet.request.RequestPostProcessor token(String role){return jwt().jwt(j->j.subject(SALE.toString()).claim("roles",List.of(role))).authorities(new SimpleGrantedAuthority("ROLE_"+role));}
    @Test void managerSearchIsNeitherPublicNorAvailableToSales() throws Exception {
        mvc.perform(get("/api/access/manager/batches/search")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/access/manager/sales/search").with(token("SALES_STAFF"))).andExpect(status().isForbidden());
        mvc.perform(get("/api/access/sale/stock/products/search").with(token("STAFF_MANAGER"))).andExpect(status().isForbidden());
        verifyNoInteractions(reader,directory);
    }
    @Test void issuedKeysAlwaysUseAuthenticatedSaleIgnoringForeignSaleParameter() throws Exception {
        when(reader.keys(any(),anyString(),any())).thenReturn(new CursorPage<>(List.of(),20,false,null,0L));
        mvc.perform(get("/api/access/sale/issued/search").with(token("SALES_STAFF")).param("saleId",UUID.randomUUID().toString())).andExpect(status().isOk());
        verify(reader).keys(any(),eq("SALES_STAFF:"+SALE),argThat(filter->SALE.equals(filter.saleId())));
    }
    @Test void stockAlwaysUsesAuthenticatedSale() throws Exception {
        when(reader.counts(any(),anyString(),anyBoolean(),any(),any(),any(),anyBoolean(),anyBoolean())).thenReturn(new CursorPage<>(List.of(),20,false,null,0L));
        mvc.perform(get("/api/access/sale/stock/batches/search").with(token("SALES_STAFF")).param("saleId",UUID.randomUUID().toString())).andExpect(status().isOk());
        verify(reader).counts(any(),eq("SALES_STAFF:"+SALE),eq(true),eq(SALE),isNull(),isNull(),eq(false),eq(false));
    }
    @Test void invalidSearchFailsBeforeAnyDatabaseOrDirectoryRead() throws Exception {
        mvc.perform(get("/api/access/manager/batches/search").with(token("STAFF_MANAGER")).param("size","51")).andExpect(status().isBadRequest());
        mvc.perform(get("/api/access/manager/batches/search").with(token("STAFF_MANAGER")).param("month","2026-13")).andExpect(status().isBadRequest()).andExpect(jsonPath("$.message").value("Tháng phải có định dạng năm-tháng hợp lệ."));
        verifyNoInteractions(reader,directory);
    }
}
