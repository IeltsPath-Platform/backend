package com.ieltspath.access.api.exception;

import com.ieltspath.access.application.exception.KeyDistributionException;
import com.ieltspath.access.application.exception.KeyDistributionException.Kind;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** The kind of a key distribution refusal is the application's word; the API layer gives it its HTTP status. */
class KeyDistributionStatusMappingTest {

    @RestController
    static class ProbeController {
        @GetMapping("/probe")
        String probe(@RequestParam("refusal") String refusal) {
            throw switch (refusal) {
                case "notEnoughKeys" -> KeyDistributionException.notEnoughKeys(3);
                case "noKeyAvailable" -> KeyDistributionException.noKeyAvailable();
                case "keyNotFound" -> KeyDistributionException.keyNotFound();
                case "batchNotFound" -> KeyDistributionException.batchNotFound();
                case "codeNotStored" -> KeyDistributionException.codeNotStored();
                case "keyNotIssued" -> KeyDistributionException.keyNotIssued();
                case "saleNotEligible" -> KeyDistributionException.saleNotEligible();
                case "codeUnreadable" -> KeyDistributionException.codeUnreadable();
                case "cipherUnavailable" -> KeyDistributionException.cipherUnavailable();
                default -> new KeyDistributionException(Kind.INVALID, "INVALID_REQUEST", "Yêu cầu không hợp lệ.");
            };
        }
    }

    private final MockMvc mvc = MockMvcBuilders.standaloneSetup(new ProbeController())
            .setControllerAdvice(new GlobalExceptionHandler()).build();

    @ParameterizedTest
    @CsvSource({"notEnoughKeys,409,NOT_ENOUGH_KEYS", "noKeyAvailable,409,NO_KEY_AVAILABLE", "keyNotFound,404,KEY_NOT_FOUND",
            "batchNotFound,404,BATCH_NOT_FOUND", "codeNotStored,409,CODE_NOT_STORED", "keyNotIssued,409,KEY_NOT_ISSUED",
            "saleNotEligible,422,SALE_NOT_ELIGIBLE", "codeUnreadable,503,CODE_UNREADABLE",
            "cipherUnavailable,503,KEY_CODE_CIPHER_UNAVAILABLE", "invalid,400,INVALID_REQUEST"})
    void everyRefusalKeepsItsHttpStatusAndCode(String refusal, int status, String code) throws Exception {
        mvc.perform(get("/probe").param("refusal", refusal)).andExpect(status().is(status));
        mvc.perform(get("/probe").param("refusal", refusal)).andExpect(jsonPath("$.code").value(code));
    }

    @Test
    void theDetailsOfARefusalAreStillReturned() throws Exception {
        mvc.perform(get("/probe").param("refusal", "notEnoughKeys")).andExpect(status().isConflict())
                .andExpect(jsonPath("$.details.available").value("3"));
    }
}
