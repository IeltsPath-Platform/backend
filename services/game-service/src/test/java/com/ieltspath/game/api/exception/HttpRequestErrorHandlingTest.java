package com.ieltspath.game.api.exception;

import com.ieltspath.game.domain.exception.GameMatchNotFoundException;
import com.ieltspath.game.domain.exception.GameSessionNotFoundException;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.client.RestClientException;

import java.util.UUID;

import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Request mistakes and missing games are answered in Vietnamese, without internal ids. */
class HttpRequestErrorHandlingTest {
    private static final UUID MATCH_ID = UUID.fromString("7f1c2d3e-4a5b-4c6d-8e9f-0a1b2c3d4e5f");

    @RestController
    static class ProbeController {
        @GetMapping("/probe")
        String probe(@RequestParam("mode") String mode, @RequestParam(value = "round", required = false) Integer round) {
            return mode;
        }

        @GetMapping("/matches/{id}")
        String match(@PathVariable("id") UUID id) {
            throw new GameMatchNotFoundException(id);
        }

        @GetMapping("/sessions/{id}")
        String session(@PathVariable("id") UUID id) {
            throw new GameSessionNotFoundException(id);
        }

        @GetMapping("/content")
        String content() {
            throw new RestClientException("connection refused");
        }
    }

    private final MockMvc mvc = MockMvcBuilders.standaloneSetup(new ProbeController())
            .setControllerAdvice(new GlobalExceptionHandler())
            .build();

    @Test
    void wrongMethodIsMethodNotAllowed() throws Exception {
        mvc.perform(post("/probe"))
                .andExpect(status().isMethodNotAllowed())
                .andExpect(jsonPath("$.message").value("Phương thức này không được hỗ trợ."));
    }

    @Test
    void missingParameterIsBadRequest() throws Exception {
        mvc.perform(get("/probe"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Dữ liệu gửi lên không hợp lệ"));
    }

    @Test
    void unreadableParameterIsBadRequest() throws Exception {
        mvc.perform(get("/probe").param("mode", "SOLO").param("round", "abc"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Dữ liệu gửi lên không hợp lệ"));
    }

    @Test
    void missingMatchIsNotFoundWithoutItsId() throws Exception {
        mvc.perform(get("/matches/" + MATCH_ID))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("Không tìm thấy trận đấu"))
                .andExpect(jsonPath("$.message").value(not(containsString(MATCH_ID.toString()))));
    }

    @Test
    void missingSessionIsNotFoundWithoutItsId() throws Exception {
        mvc.perform(get("/sessions/" + MATCH_ID))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("Không tìm thấy phiên chơi"));
    }

    @Test
    void unreachableContentIsServiceUnavailableInVietnamese() throws Exception {
        mvc.perform(get("/content"))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.message").value("Chưa tải được nội dung trò chơi, vui lòng thử lại sau"));
    }
}
