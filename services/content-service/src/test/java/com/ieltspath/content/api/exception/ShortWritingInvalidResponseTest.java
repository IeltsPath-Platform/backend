package com.ieltspath.content.api.exception;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.ieltspath.content.application.service.ShortWritingSpec;
import com.ieltspath.content.domain.exception.QuestionVersionNotPublishableException;
import com.ieltspath.content.domain.exception.ShortWritingInvalidException;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.mock.web.MockHttpServletRequest;

import static org.assertj.core.api.Assertions.assertThat;

class ShortWritingInvalidResponseTest {
    private final GlobalExceptionHandler handler = new GlobalExceptionHandler();
    private final MockHttpServletRequest request = new MockHttpServletRequest("POST",
            "/api/content/admin/questions/q/versions/v/publish");

    @Test
    void aShortWritingRefusalAnswersWithItsStableCodeAndAVietnameseMessage() {
        for (ShortWritingSpec.Problem problem : ShortWritingSpec.Problem.values()) {
            var response = handler.handleShortWritingInvalid(
                    new ShortWritingInvalidException(problem.code(), problem.message()), request);

            assertThat(response.getStatusCode()).isEqualTo(HttpStatus.UNPROCESSABLE_ENTITY);
            assertThat(response.getBody().details()).containsEntry("code", problem.code());
            assertThat(response.getBody().message()).isEqualTo(problem.message()).isNotEqualTo(problem.code());
        }
    }

    @Test
    void theGenericRefusalKeepsItsOwnCode() {
        var response = handler.handleQuestionVersionNotPublishable(new QuestionVersionNotPublishableException(), request);

        assertThat(response.getBody().details()).containsEntry("code", "QUESTION_VERSION_NOT_PUBLISHABLE");
    }

    @Test
    void everyProblemIsFoundFromTheSpecItDescribes() throws Exception {
        var json = new ObjectMapper();
        var ok = "[{\"code\":\"A\",\"knowledgePointCode\":\"KP\",\"criterion\":\"c\"}]";
        String base = "{\"type\":\"ESSAY\",\"task\":\"SHORT\",\"format\":\"REWRITE\",\"minWords\":10,\"maxWords\":40,";

        assertThat(ShortWritingSpec.problem(json.readTree(base + "\"checklist\":" + ok + "}"), java.util.Set.of("KP"))).isNull();
        assertThat(ShortWritingSpec.problem(json.readTree(base + "\"checklist\":" + ok + "}"), java.util.Set.of("OTHER")))
                .isEqualTo(ShortWritingSpec.Problem.CHECKLIST);
        assertThat(ShortWritingSpec.problem(json.readTree(base.replace("REWRITE", "LETTER") + "\"checklist\":" + ok + "}"),
                java.util.Set.of("KP"))).isEqualTo(ShortWritingSpec.Problem.SHAPE);
        assertThat(ShortWritingSpec.problem(json.readTree("{\"type\":\"CHOICE\"}"), java.util.Set.of("KP")))
                .isEqualTo(ShortWritingSpec.Problem.SHAPE);
    }
}
