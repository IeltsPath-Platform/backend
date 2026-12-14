package com.ieltspath.content.api.controller;

import com.ieltspath.commonsecurity.currentuser.CurrentUserProvider;
import com.ieltspath.content.domain.vo.BandRange;
import com.ieltspath.content.api.dto.request.CreateTopicRequest;
import com.ieltspath.content.api.dto.request.ReorderTopicsRequest;
import com.ieltspath.content.api.dto.request.UpdateTopicRequest;
import com.ieltspath.content.api.dto.response.TopicResponse;
import com.ieltspath.content.api.dto.response.TopicTreeResponse;
import com.ieltspath.content.application.command.CreateTopicCommand;
import com.ieltspath.content.application.command.UpdateTopicCommand;
import com.ieltspath.content.application.result.TopicResult;
import com.ieltspath.content.application.usecase.CodeSettingsUseCases;
import com.ieltspath.content.application.usecase.GetTopicTreeUseCase;
import com.ieltspath.content.application.usecase.GetTopicUseCase;
import com.ieltspath.content.application.usecase.ReorderTopicsUseCase;
import com.ieltspath.content.application.usecase.UpdateTopicUseCase;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping({"/api/content/topics", "/api/content/admin/topics"})
@RequiredArgsConstructor
public class TopicController {

    private final GetTopicTreeUseCase getTopicTreeUseCase;
    private final GetTopicUseCase getTopicUseCase;
    private final CodeSettingsUseCases codeSettings;
    private final UpdateTopicUseCase updateTopicUseCase;
    private final ReorderTopicsUseCase reorderTopicsUseCase;
    private final CurrentUserProvider currentUser;

    @GetMapping
    @PreAuthorize("hasAnyRole('CONTENT_AUTHOR', 'CUSTOMER')")
    public List<TopicTreeResponse> getTopicTree() {
        var topics = currentUser.requireRoles().contains("CONTENT_AUTHOR")
                ? getTopicTreeUseCase.execute() : getTopicTreeUseCase.executeForLearner();
        return topics.stream()
                .map(TopicTreeResponse::from)
                .toList();
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAnyRole('CONTENT_AUTHOR', 'CUSTOMER')")
    public TopicResponse getTopic(@PathVariable("id") UUID id) {
        return TopicResponse.from(currentUser.requireRoles().contains("CONTENT_AUTHOR")
                ? getTopicUseCase.execute(id) : getTopicUseCase.executeForLearner(id));
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasRole('CONTENT_AUTHOR')")
    public TopicResponse createTopic(@Valid @RequestBody CreateTopicRequest request) {
        TopicResult result = codeSettings.createTopic(new CreateTopicCommand(
                request.parentTopicId(),
                request.code(),
                request.name(),
                request.sortOrder(),
                BandRange.of(request.bandMin(), request.bandMax()),
                request.skill(),
                request.courseId(),
                request.description()
        ));
        return TopicResponse.from(result);
    }

    /** Reorders all topics of one parent in one transaction; see lesson-authoring-v1 for the rules. */
    @PutMapping("/order")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @PreAuthorize("hasRole('CONTENT_AUTHOR')")
    public void reorderTopics(@Valid @RequestBody ReorderTopicsRequest request) {
        reorderTopicsUseCase.execute(request.parentTopicId(), request.topicIds());
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasRole('CONTENT_AUTHOR')")
    public TopicResponse updateTopic(
            @PathVariable("id") UUID id,
            @Valid @RequestBody UpdateTopicRequest request
    ) {
        TopicResult result = updateTopicUseCase.execute(new UpdateTopicCommand(
                id,
                request.parentTopicId(),
                request.name(),
                request.sortOrder(),
                request.status(),
                BandRange.of(request.bandMin(), request.bandMax()),
                request.skill(),
                request.courseId(),
                request.description()
        ));
        return TopicResponse.from(result);
    }
}
