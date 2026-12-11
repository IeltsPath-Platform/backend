package com.ieltspath.library.api.exception;

import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.http.HttpStatus;
import com.ieltspath.commonsecurity.error.VietnameseErrorMessages;
import com.ieltspath.library.domain.exception.VocabularyNotFoundException;
import com.ieltspath.library.application.exception.StudyRequestException;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** A request sent with a method the route does not accept is a client error, never a 500. */
class HttpRequestErrorHandlingTest {

    @RestController
    @RequestMapping({"/api/content/vocabulary", "/api/learning-support/flashcards"})
    static class ProbeController {
        @GetMapping("/probe")
        String probe() {
            return "ok";
        }

        @PostMapping("/probe")
        Map<String, Object> body(@RequestBody Map<String, Object> body) {
            return body;
        }

        @GetMapping("/forbidden")
        String forbidden() {
            throw new AccessDeniedException("Denied");
        }

        @GetMapping("/missing")
        String missing() {
            throw new VocabularyNotFoundException(UUID.randomUUID());
        }

        @GetMapping("/unexpected")
        String unexpected() {
            throw new RuntimeException("Unexpected failure");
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

    @ParameterizedTest
    @ValueSource(strings = {"/api/content/vocabulary", "/api/learning-support/flashcards"})
    void malformedJsonKeepsThePathSpecificVietnameseMessage(String path) throws Exception {
        String message = path.startsWith("/api/learning-support/") ? "Dữ liệu không hợp lệ"
                : "Nội dung gửi lên không đúng định dạng. Vui lòng kiểm tra lại.";
        mvc.perform(post(path + "/probe").contentType("application/json").content("{"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("Bad Request"))
                .andExpect(jsonPath("$.message").value(message));
    }

    @ParameterizedTest
    @ValueSource(strings = {"/api/content/vocabulary", "/api/learning-support/flashcards"})
    void commonFailuresKeepTheirStatusAndReasonPhraseWithVietnameseMessages(String path) throws Exception {
        String[] suffixes = {"forbidden", "missing", "unexpected"};
        int[] statuses = {403, 404, 500};
        for (int index = 0; index < suffixes.length; index++) {
            var result = mvc.perform(get(path + "/" + suffixes[index])).andExpect(status().is(statuses[index]))
                    .andExpect(jsonPath("$.error").value(HttpStatus.valueOf(statuses[index]).getReasonPhrase())).andReturn();
            String message = new com.fasterxml.jackson.databind.ObjectMapper()
                    .readTree(result.getResponse().getContentAsByteArray()).get("message").asText();
            assertThat(VietnameseErrorMessages.isVietnamese(message)).as(path + suffixes[index]).isTrue();
        }
    }

    @Test
    void studyErrorsAlsoUseTheSafetyNetAndKeepTheirCodeAndDetails() {
        var request = new org.springframework.mock.web.MockHttpServletRequest("POST", "/api/learning-support/vocabulary-study/probe");
        var response = new GlobalExceptionHandler().handleStudyRequest(
                new StudyRequestException(StudyRequestException.Kind.CONFLICT, "STUDY_CONFLICT", "Untranslated failure",
                        Map.of("state", "PENDING")), request);

        assertThat(response.getStatusCode().value()).isEqualTo(409);
        assertThat(response.getBody().error()).isEqualTo("Conflict");
        assertThat(response.getBody().message()).isEqualTo("Thao tác xung đột với trạng thái hiện tại của dữ liệu.");
        assertThat(response.getBody().code()).isEqualTo("STUDY_CONFLICT");
        assertThat(response.getBody().details()).containsEntry("state", "PENDING");
    }

    @ParameterizedTest
    @ValueSource(strings = {"/api/content/vocabulary", "/api/learning-support/flashcards"})
    void validationKeepsThePathSpecificVietnameseMessage(String path) {
        var request = new org.springframework.mock.web.MockHttpServletRequest("POST", path);
        var response = new GlobalExceptionHandler().handleMethodValidation(
                new jakarta.validation.ConstraintViolationException(java.util.Set.of()), request);

        assertThat(response.getStatusCode().value()).isEqualTo(400);
        assertThat(response.getBody().message()).isEqualTo(path.startsWith("/api/learning-support/")
                ? "Dữ liệu không hợp lệ" : "Dữ liệu gửi lên không hợp lệ. Vui lòng kiểm tra lại.");
    }
}
