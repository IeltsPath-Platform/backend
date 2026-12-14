package com.ieltspath.user.api.controller;

import com.ieltspath.user.application.port.StaffDirectoryReader;
import com.ieltspath.user.application.usecase.LookupStaffDirectoryUseCase;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/internal/users/staff-directory/v1")
@RequiredArgsConstructor
public class StaffDirectoryController {
    private static final String ASSESSMENT = UUID.nameUUIDFromBytes("assessment-service".getBytes(StandardCharsets.UTF_8)).toString();
    private final LookupStaffDirectoryUseCase lookup;
    @PostMapping("/lookup")
    public Response lookup(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody Request request) {
        if (jwt == null || !ASSESSMENT.equals(jwt.getSubject())
                || !com.ieltspath.commonsecurity.jwt.InternalJwtAuthorities.claimRoles(jwt).contains("CUSTOMER"))
            throw new AccessDeniedException("Chỉ dịch vụ khảo thí được tra cứu danh bạ giám khảo.");
        return new Response(lookup.execute(request.userIds()));
    }
    public record Request(@NotNull(message = "Vui lòng cung cấp danh sách giám khảo.") @Size(min = 1, max = 50, message = "Vui lòng chọn từ 1 đến 50 giám khảo.") List<@NotNull(message = "Mã giám khảo không được để trống.") UUID> userIds) {}
    public record Response(List<StaffDirectoryReader.Entry> items) {}
}
