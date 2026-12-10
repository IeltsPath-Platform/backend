package com.ieltspath.library.api.exception;

import org.junit.jupiter.api.Test;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** A request sent with a method the route does not accept is a client error, never a 500. */
class HttpRequestErrorHandlingTest {

    @RestController
    static class ProbeController {
        @GetMapping("/api/content/vocabulary/probe")
        String probe() {
            return "ok";
        }

        @GetMapping("/api/content/vocabulary/denied")
        String denied() {
            throw new AccessDeniedException("Access Denied");
        }

        @GetMapping("/api/content/vocabulary/english-error")
        String englishError() {
            throw new IllegalArgumentException("raw english failure");
        }
    }

    private final MockMvc mvc = MockMvcBuilders.standaloneSetup(new ProbeController())
            .setControllerAdvice(new GlobalExceptionHandler())
            .build();

    @Test
    void wrongMethodIsMethodNotAllowed() throws Exception {
        mvc.perform(delete("/api/content/vocabulary/probe"))
                .andExpect(status().isMethodNotAllowed())
                .andExpect(jsonPath("$.message").value("Phương thức này không được hỗ trợ."));
    }

    @Test
    void accessDeniedReturnsVietnameseMessage() throws Exception {
        mvc.perform(get("/api/content/vocabulary/denied"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.message").value("Bạn không có quyền thực hiện thao tác này"));
    }

    @Test
    void nonVietnameseErrorIsReplacedByVietnameseFallback() throws Exception {
        mvc.perform(get("/api/content/vocabulary/english-error"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Dữ liệu gửi lên không hợp lệ."));
    }
}
