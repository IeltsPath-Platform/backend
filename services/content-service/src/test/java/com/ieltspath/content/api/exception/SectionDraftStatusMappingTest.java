package com.ieltspath.content.api.exception;

import com.ieltspath.content.application.exception.SectionDraftException;
import com.ieltspath.content.application.exception.SectionDraftException.Kind;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** The kind of a section draft refusal is the application's word; the API layer gives it its HTTP status. */
class SectionDraftStatusMappingTest {

    @RestController
    static class ProbeController {
        @GetMapping("/probe")
        String probe(@RequestParam("kind") Kind kind) {
            throw new SectionDraftException(kind, "SOME_CODE", "Bản nháp đã thay đổi.", Map.of("revision", 3));
        }
    }

    private final MockMvc mvc = MockMvcBuilders.standaloneSetup(new ProbeController())
            .setControllerAdvice(new GlobalExceptionHandler()).build();

    @ParameterizedTest
    @CsvSource({"INVALID,400", "CONFLICT,409", "REJECTED,422"})
    void eachKindKeepsItsHttpStatusAndTheCodeAndDetailsAreReturned(Kind kind, int status) throws Exception {
        mvc.perform(get("/probe").param("kind", kind.name())).andExpect(status().is(status))
                .andExpect(jsonPath("$.details.code").value("SOME_CODE"))
                .andExpect(jsonPath("$.details.revision").value(3));
    }
}
