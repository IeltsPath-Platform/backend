package com.ieltspath.content.api.controller;

import com.ieltspath.content.application.usecase.ExamQuarterUseCase;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@RestController
@RequestMapping("/api/content/admin/packages/{id}/exam-quarter")
@RequiredArgsConstructor
@PreAuthorize("hasRole('CONTENT_AUTHOR')")
public class ExamQuarterController {
    private final ExamQuarterUseCase examQuarter;

    public record Quarter(String examQuarter) {}

    @GetMapping
    public Quarter get(@PathVariable("id") UUID id) {
        return new Quarter(examQuarter.get(id));
    }

    @PutMapping
    public Quarter set(@PathVariable("id") UUID id, @RequestBody Quarter request) {
        return new Quarter(examQuarter.set(id, request.examQuarter()));
    }
}