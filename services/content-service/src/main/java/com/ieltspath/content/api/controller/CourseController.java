package com.ieltspath.content.api.controller;

import com.ieltspath.commonsecurity.currentuser.CurrentUserProvider;
import com.ieltspath.content.api.dto.request.CreateCourseRequest;
import com.ieltspath.content.api.dto.request.UpdateCourseRequest;
import com.ieltspath.content.api.dto.response.CourseResponse;
import com.ieltspath.content.application.command.CreateCourseCommand;
import com.ieltspath.content.application.command.UpdateCourseCommand;
import com.ieltspath.content.application.usecase.DeleteCourseUseCase;
import com.ieltspath.content.application.usecase.UpdateCourseUseCase;
import com.ieltspath.content.application.usecase.ListCoursesUseCase;
import com.ieltspath.content.application.usecase.CodeSettingsUseCases;
import com.ieltspath.content.domain.vo.MediaReferencePolicy;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import java.util.List;
import java.util.UUID;

@RestController
@RequiredArgsConstructor
public class CourseController {
    private final CodeSettingsUseCases codeSettings;
    private final UpdateCourseUseCase updateCourse;
    private final DeleteCourseUseCase deleteCourse;
    private final ListCoursesUseCase listCourses;
    private final MediaReferencePolicy mediaPolicy;
    private final CurrentUserProvider currentUser;

    @GetMapping("/api/content/courses")
    @PreAuthorize("hasAnyRole('CONTENT_AUTHOR', 'CUSTOMER', 'EXAMINER')")
    public List<CourseResponse> list() {
        var courses = currentUser.requireRoles().contains("CONTENT_AUTHOR")
                ? listCourses.execute() : listCourses.executeForLearner();
        return courses.stream().map(result -> CourseResponse.from(result, mediaPolicy)).toList();
    }

    @PostMapping("/api/content/admin/courses")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasRole('CONTENT_AUTHOR')")
    public CourseResponse create(@Valid @RequestBody CreateCourseRequest request) {
        return CourseResponse.from(codeSettings.createCourse(new CreateCourseCommand(request.code(), request.name(),
                request.bandLevel(), request.coverImageUrl(), request.description(), request.skillUnlockPoints(),
                request.comboUnlockPoints(), Boolean.TRUE.equals(request.free()), request.bannerImageUrl(), request.status())), mediaPolicy);
    }

    @PutMapping("/api/content/admin/courses/{id}")
    @PreAuthorize("hasRole('CONTENT_AUTHOR')")
    public CourseResponse update(@PathVariable("id") UUID id, @Valid @RequestBody UpdateCourseRequest request) {
        return CourseResponse.from(updateCourse.execute(new UpdateCourseCommand(id, request.name(),
                request.bandLevel(), request.status(), request.coverImageUrl(), request.description(),
                request.skillUnlockPoints(), request.comboUnlockPoints(), request.free(), request.bannerImageUrl())), mediaPolicy);
    }

    @DeleteMapping("/api/content/admin/courses/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @PreAuthorize("hasRole('CONTENT_AUTHOR')")
    public void delete(@PathVariable("id") UUID id) {
        deleteCourse.execute(id);
    }
}
