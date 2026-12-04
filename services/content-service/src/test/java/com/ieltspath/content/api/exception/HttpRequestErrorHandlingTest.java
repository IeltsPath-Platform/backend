package com.ieltspath.content.api.exception;

import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Mistakes in how a request is sent are answered as client errors in Vietnamese, never as 500. */
class HttpRequestErrorHandlingTest {

    @RestController
    static class ProbeController {
        @GetMapping("/practice-tests/formats")
        String formats(@RequestParam("skill") String skill) {
            return skill;
        }
    }

    private final MockMvc mvc = MockMvcBuilders.standaloneSetup(new ProbeController())
            .setControllerAdvice(new GlobalExceptionHandler())
            .build();

    @Test
    void wrongMethodIsMethodNotAllowed() throws Exception {
        mvc.perform(post("/practice-tests/formats"))
                .andExpect(status().isMethodNotAllowed())
                .andExpect(jsonPath("$.message").value("Phương thức này không được hỗ trợ."));
    }

    @Test
    void aPathNoControllerServesIsNotFoundNotAServerError() throws Exception {
        mvc.perform(get("/api/content/admin/overview/question-labels"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("Không tìm thấy dữ liệu được yêu cầu."));
    }

    @Test
    void missingParameterIsBadRequestNamingTheParameter() throws Exception {
        mvc.perform(get("/practice-tests/formats"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Thiếu tham số skill"));
    }
}
