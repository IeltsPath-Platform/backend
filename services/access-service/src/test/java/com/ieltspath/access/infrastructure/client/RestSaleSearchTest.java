package com.ieltspath.access.infrastructure.client;

import com.ieltspath.commonresilience.ResilientCall;
import com.ieltspath.search.*;
import org.junit.jupiter.api.*;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;
import org.springframework.web.context.request.*;
import static org.assertj.core.api.Assertions.*;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.*;
import static org.springframework.test.web.client.response.MockRestResponseCreators.*;

class RestSaleSearchTest {
    @AfterEach void clearContext(){RequestContextHolder.resetRequestAttributes();org.springframework.security.core.context.SecurityContextHolder.clearContext();}
    @Test void forwardsCursorAndBearerAndPreservesDownstreamCursorError(){
        var request=new MockHttpServletRequest();request.addHeader("Authorization","Bearer forwarded");request.addHeader("X-Correlation-Id","test-correlation");
        RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(request));
        var jwt=org.springframework.security.oauth2.jwt.Jwt.withTokenValue("forwarded").header("alg","HS256").subject(java.util.UUID.randomUUID().toString()).build();
        org.springframework.security.core.context.SecurityContextHolder.getContext().setAuthentication(new org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken(jwt,java.util.List.of(new org.springframework.security.core.authority.SimpleGrantedAuthority("ROLE_STAFF_MANAGER"))));
        var builder=RestClient.builder().baseUrl("http://user.test");
        var server=MockRestServiceServer.bindTo(builder).build();
        var client=new RestSaleDirectory(builder.build(),ResilientCall.isolatedDefault());
        server.expect(requestTo("http://user.test/internal/users/sales-staff/search?q=An&size=1&includeTotal=true&sort=NAME_ASC&cursor=stale&active=true"))
                .andExpect(header("Authorization","Bearer forwarded"))
                .andRespond(withBadRequest().contentType(MediaType.APPLICATION_JSON).body("{\"code\":\"CURSOR_EXPIRED\",\"message\":\"Mốc tải thêm đã hết hạn.\"}"));
        assertThatThrownBy(()->client.search(new SearchRequest("An",1,"stale",true,"NAME_ASC"),true))
                .isInstanceOfSatisfying(InvalidSearchException.class,error->assertThat(error.code()).isEqualTo("CURSOR_EXPIRED"));
        server.verify();
    }
}
