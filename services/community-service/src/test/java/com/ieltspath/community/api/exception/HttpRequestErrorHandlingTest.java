package com.ieltspath.community.api.exception;

import com.ieltspath.commonsecurity.error.VietnameseErrorMessages;
import com.ieltspath.commonstorage.StorageException;
import com.ieltspath.community.domain.exception.CommunityForbiddenException;
import com.ieltspath.community.domain.exception.CommunityNotFoundException;
import jakarta.validation.ConstraintViolationException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.multipart.MaxUploadSizeExceededException;

import java.util.Map;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class HttpRequestErrorHandlingTest {
    private final GlobalExceptionHandler handler = new GlobalExceptionHandler();
    private final MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/community/probe");
    private final MockMvc mvc = MockMvcBuilders.standaloneSetup(new ProbeController())
            .setControllerAdvice(handler).build();

    @RestController
    static class ProbeController {
        @PostMapping("/errors/body")
        Map<String, Object> body(@RequestBody Map<String, Object> body) {
            return body;
        }

        @GetMapping("/errors/{kind}")
        String fail(@PathVariable String kind) {
            throw switch (kind) {
                case "forbidden" -> new AccessDeniedException("Denied");
                case "missing" -> new CommunityNotFoundException(null);
                default -> new RuntimeException("Unexpected failure");
            };
        }
    }

    @Test
    void malformedJsonExplainsTheInvalidBody() throws Exception {
        mvc.perform(post("/errors/body").contentType("application/json").content("{"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("Bad Request"))
                .andExpect(jsonPath("$.message").value(
                        "Nội dung gửi lên có giá trị không hợp lệ hoặc không đọc được. Vui lòng kiểm tra lại."));
    }

    @Test
    void unsupportedMethodUsesVietnamese() throws Exception {
        mvc.perform(delete("/errors/body"))
                .andExpect(status().isMethodNotAllowed())
                .andExpect(jsonPath("$.error").value("Method Not Allowed"))
                .andExpect(jsonPath("$.message").value("Phương thức này không được hỗ trợ."));
    }

    @ParameterizedTest
    @CsvSource({
            "forbidden,403,Bạn không được phép thực hiện thao tác này.",
            "missing,404,Không tìm thấy nội dung được yêu cầu.",
            "unexpected,500,Hệ thống gặp lỗi không xác định. Vui lòng thử lại sau."
    })
    void commonFailuresKeepTheirSpecificVietnameseMessage(String kind, int code, String message) throws Exception {
        assertThat(VietnameseErrorMessages.isVietnamese(message)).isTrue();
        mvc.perform(get("/errors/" + kind))
                .andExpect(status().is(code))
                .andExpect(jsonPath("$.error").value(HttpStatus.valueOf(code).getReasonPhrase()))
                .andExpect(jsonPath("$.message").value(message));
    }

    @Test
    void parameterNamesStayInDetailsInsteadOfTheMessage() {
        var mismatch = handler.typeMismatch(new MethodArgumentTypeMismatchException(
                "bad", Integer.class, "pageSize", null, new NumberFormatException()), request);
        var missing = handler.missingParam(new MissingServletRequestParameterException("pageSize", "int"), request);

        assertThat(mismatch.getStatusCode().value()).isEqualTo(400);
        assertThat(mismatch.getBody().message()).isEqualTo("Giá trị gửi lên không hợp lệ. Vui lòng kiểm tra lại.");
        assertThat(missing.getStatusCode().value()).isEqualTo(400);
        assertThat(missing.getBody().message()).isEqualTo("Thiếu thông tin bắt buộc trong yêu cầu. Vui lòng kiểm tra lại.");
        assertThat(mismatch.getBody().details()).containsEntry("parameter", "pageSize");
        assertThat(missing.getBody().details()).containsEntry("parameter", "pageSize");
    }

    @Test
    void constraintFileAndConcurrentUpdateErrorsKeepTheirMeaning() {
        var constraint = handler.constraintViolation(new ConstraintViolationException(Set.of()), request);
        var size = handler.maxUploadSize(new MaxUploadSizeExceededException(10), request);
        var conflict = handler.conflict(new DataIntegrityViolationException("Concurrent update"), request);

        assertThat(constraint.getStatusCode().value()).isEqualTo(400);
        assertThat(constraint.getBody().message()).isEqualTo("Dữ liệu gửi lên chưa đáp ứng điều kiện. Vui lòng kiểm tra lại.");
        assertThat(size.getStatusCode().value()).isEqualTo(413);
        assertThat(size.getBody().message()).isEqualTo("Kích thước tệp vượt quá giới hạn cho phép.");
        assertThat(conflict.getStatusCode().value()).isEqualTo(409);
        assertThat(conflict.getBody().message()).isEqualTo("Nội dung đã được cập nhật. Vui lòng tải lại và thử lại.");
    }

    @Test
    void storageErrorsKeepTheirStatusAndSpecificMessage() {
        var unavailable = handler.storage(StorageException.withoutObject("put", StorageException.Reason.UNAVAILABLE), request);
        var failed = handler.storage(StorageException.withoutObject("put", StorageException.Reason.UPSTREAM_ERROR), request);

        assertThat(unavailable.getStatusCode().value()).isEqualTo(503);
        assertThat(unavailable.getBody().error()).isEqualTo("Service Unavailable");
        assertThat(unavailable.getBody().message()).isEqualTo("Dịch vụ lưu trữ tạm thời không khả dụng. Vui lòng thử lại sau.");
        assertThat(failed.getStatusCode().value()).isEqualTo(500);
        assertThat(failed.getBody().message()).isEqualTo("Thao tác lưu trữ thất bại. Vui lòng thử lại sau.");
    }

    @Test
    void businessForbiddenErrorsKeepTheirCodeAndVietnameseMessage() {
        var response = handler.forbidden(new CommunityForbiddenException("Bạn chưa đạt thành tích này.", "ACHIEVEMENT_NOT_EARNED"), request);

        assertThat(response.getStatusCode().value()).isEqualTo(403);
        assertThat(response.getBody().message()).isEqualTo("Bạn chưa đạt thành tích này.");
        assertThat(response.getBody().details()).containsEntry("code", "ACHIEVEMENT_NOT_EARNED");
    }
}
