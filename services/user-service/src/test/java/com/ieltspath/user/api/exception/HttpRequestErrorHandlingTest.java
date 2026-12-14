package com.ieltspath.user.api.exception;

import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.security.access.AccessDeniedException;
import com.ieltspath.commonsecurity.error.VietnameseErrorMessages;
import com.ieltspath.user.application.exception.LoginLimiterUnavailableException;
import com.ieltspath.user.domain.exception.ResourceNotFoundException;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** A request sent with a method the route does not accept is a client error, never a 500. */
class HttpRequestErrorHandlingTest {

    @RestController
    static class ProbeController {
        @PostMapping("/auth/login")
        String login(@RequestBody Map<String, Object> body) {
            throw new LoginLimiterUnavailableException(null);
        }

        @GetMapping("/errors/forbidden")
        String forbidden() {
            throw new AccessDeniedException("Denied");
        }

        @GetMapping("/errors/missing")
        String missing() {
            throw new ResourceNotFoundException();
        }

        @GetMapping("/errors/unexpected")
        String unexpected() {
            throw new RuntimeException("Unexpected failure");
        }
    }

    private final MockMvc mvc = MockMvcBuilders.standaloneSetup(new ProbeController())
            .setControllerAdvice(new GlobalExceptionHandler())
            .build();

    @Test
    void wrongMethodIsMethodNotAllowed() throws Exception {
        mvc.perform(get("/auth/login"))
                .andExpect(status().isMethodNotAllowed())
                .andExpect(jsonPath("$.message").value("Phương thức này không được hỗ trợ."));
    }

    @Test
    void malformedJsonReturnsVietnameseBadRequest() throws Exception {
        mvc.perform(post("/auth/login").contentType("application/json").content("{"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Dữ liệu không hợp lệ"));
    }

    @Test
    void deniedMissingAndUnexpectedErrorsKeepTheirStatusesAndVietnameseMessages() throws Exception {
        String[] paths = {"forbidden", "missing", "unexpected"};
        int[] statuses = {403, 404, 500};
        for (int index = 0; index < paths.length; index++) {
            var result = mvc.perform(get("/errors/" + paths[index])).andExpect(status().is(statuses[index]))
                    .andReturn();
            String message = new com.fasterxml.jackson.databind.ObjectMapper()
                    .readTree(result.getResponse().getContentAsByteArray()).get("message").asText();
            assertThat(VietnameseErrorMessages.isVietnamese(message)).as(paths[index]).isTrue();
        }
    }

    @Test
    void unavailableLoginLimiterReturnsServiceUnavailableWithStableCodes() throws Exception {
        mvc.perform(post("/auth/login").contentType("application/json").content("{}"))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.code").value("LOGIN_TEMPORARILY_UNAVAILABLE"))
                .andExpect(jsonPath("$.details.code").value("LOGIN_TEMPORARILY_UNAVAILABLE"))
                .andExpect(jsonPath("$.message").value("Đăng nhập tạm thời không khả dụng. Vui lòng thử lại sau."));
    }
}
