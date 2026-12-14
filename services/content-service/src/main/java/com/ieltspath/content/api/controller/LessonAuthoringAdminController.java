package com.ieltspath.content.api.controller;

import com.ieltspath.content.api.dto.request.*;
import com.ieltspath.content.application.result.LessonAuthoringResult;
import com.ieltspath.content.application.result.LessonAuthoringSummaryResult;
import com.ieltspath.content.application.usecase.LessonAuthoringUseCase;
import com.ieltspath.content.application.usecase.LessonQuestionSourcesUseCase;
import com.ieltspath.content.application.usecase.CodeSettingsUseCases;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.UUID;

@RestController
@RequestMapping("/api/content/admin")
@PreAuthorize("hasRole('CONTENT_AUTHOR')")
public class LessonAuthoringAdminController {
    private final LessonAuthoringUseCase authoring;
    private final CodeSettingsUseCases codeSettings;
    private final LessonQuestionSourcesUseCase questionSources;
    public LessonAuthoringAdminController(LessonAuthoringUseCase authoring, CodeSettingsUseCases codeSettings,
                                          LessonQuestionSourcesUseCase questionSources) {
        this.authoring = authoring;
        this.codeSettings = codeSettings;
        this.questionSources = questionSources;
    }

    @GetMapping("/topics/{topicId}/lessons") public java.util.List<LessonAuthoringSummaryResult> list(@PathVariable("topicId") UUID topicId) { return authoring.list(topicId); }
    @PostMapping("/topics/{topicId}/lessons") @ResponseStatus(HttpStatus.CREATED)
    public LessonAuthoringResult create(@PathVariable("topicId") UUID topicId, @Valid @RequestBody CreateLessonRequest r) { return codeSettings.createLesson(topicId,r.code(),r.title(),r.summary(),r.summaryMarkdown(),r.estimatedMinutes(),r.sortOrder()); }
    @PutMapping("/topics/{topicId}/lessons/order") @ResponseStatus(HttpStatus.NO_CONTENT)
    public void reorder(@PathVariable("topicId") UUID topicId,@Valid @RequestBody UpdateLessonOrderRequest r){authoring.reorderLessons(topicId,r.lessonIds());}
    @GetMapping("/lessons/{lessonId}") public LessonAuthoringResult get(@PathVariable("lessonId") UUID id){return authoring.get(id);}
    @PutMapping("/lessons/{lessonId}") public LessonAuthoringResult update(@PathVariable("lessonId") UUID id,@Valid @RequestBody UpdateLessonRequest r){return authoring.update(id,r.title(),r.summary(),r.summaryMarkdown(),r.estimatedMinutes());}
    @PutMapping("/lessons/{lessonId}/knowledge-points") @ResponseStatus(HttpStatus.NO_CONTENT)
    public void points(@PathVariable("lessonId") UUID id,@Valid @RequestBody ReplaceLessonKnowledgePointsRequest r){authoring.knowledgePoints(id,r.knowledgePointIds());}
    @PostMapping("/lessons/{lessonId}/blocks") @ResponseStatus(HttpStatus.CREATED)
    public LessonAuthoringResult addBlock(@PathVariable("lessonId") UUID id,@Valid @RequestBody LessonBlockRequest r){return authoring.addBlock(id,r.blockType(),r.sortOrder(),r.textContent(),r.assetId(),r.vocabularySenseIds(),r.questionVersionIds(),r.knowledgePointIds());}
    /** The passage is stored and added to the lesson together, so an author never handles an asset id. */
    @PostMapping("/lessons/{lessonId}/passages") @ResponseStatus(HttpStatus.CREATED)
    public LessonAuthoringResult addPassage(@PathVariable("lessonId") UUID id,@Valid @RequestBody AddLessonPassageRequest r){return authoring.addPassage(id,r.text(),r.knowledgePointIds());}
    /** The recording is uploaded first; this stores it with its transcript and adds it to the lesson together. */
    @PostMapping("/lessons/{lessonId}/audio") @ResponseStatus(HttpStatus.CREATED)
    public LessonAuthoringResult addAudio(@PathVariable("lessonId") UUID id,@Valid @RequestBody AddLessonAudioRequest r){return authoring.addAudio(id,r.mediaReference(),r.durationSeconds(),r.transcript(),r.knowledgePointIds());}
    @GetMapping("/lessons/{lessonId}/question-sources")
    public QuestionSources questionSources(@PathVariable("lessonId") UUID id){
        var found = questionSources.execute(id);
        return new QuestionSources(found.sources().stream().map(QuestionSource::of).toList(), found.points());
    }
    @PutMapping("/lessons/{lessonId}/blocks/{blockId}")
    public LessonAuthoringResult updateBlock(@PathVariable("lessonId") UUID lessonId,@PathVariable("blockId") UUID blockId,@Valid @RequestBody LessonBlockRequest request){return authoring.updateBlock(lessonId,blockId,request.blockType(),request.sortOrder(),request.textContent(),request.assetId(),request.vocabularySenseIds(),request.questionVersionIds(),request.knowledgePointIds(),request.expectedQuestionVersionIds());}
    @DeleteMapping("/lessons/{lessonId}/blocks/{blockId}") @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteBlock(@PathVariable("lessonId") UUID id,@PathVariable("blockId") UUID bid){authoring.deleteBlock(id,bid);}
    @PutMapping("/lessons/{lessonId}/blocks/order") @ResponseStatus(HttpStatus.NO_CONTENT)
    public void reorderBlocks(@PathVariable("lessonId") UUID id,@Valid @RequestBody UpdateBlockOrderRequest r){authoring.reorderBlocks(id,r.blockIds());}
    @PostMapping("/lessons/{lessonId}/publish") public LessonAuthoringResult publish(@PathVariable("lessonId") UUID id){return authoring.publish(id);}
    @PostMapping("/lessons/{lessonId}/questions/publish-drafts") public Result publishDraftQuestions(@PathVariable("lessonId") UUID id){return new Result(authoring.publishDraftQuestions(id));}
    @PostMapping("/lessons/{lessonId}/archive") public LessonAuthoringResult archive(@PathVariable("lessonId") UUID id){return authoring.archive(id);}
    public record Result(int publishedCount) {}
    /** What to ask for in a lesson: the sources to choose from, and for each knowledge point which kind it is written from, if any. */
    public record QuestionSources(java.util.List<QuestionSource> sources, java.util.List<LessonQuestionSourcesUseCase.PointSource> points) {}
    /** A passage or transcript to choose as the source of questions, with the start of its text to tell it apart. */
    public record QuestionSource(UUID assetId, UUID blockId, int sortOrder, String type, int words, String excerpt,
                                 java.util.List<UUID> knowledgePointIds) {
        static QuestionSource of(com.ieltspath.content.application.port.LessonSourceStore.Source source) {
            String text = com.ieltspath.content.application.service.SourceText.normalize(source.text());
            String excerpt = text.length() <= 160 ? text : text.substring(0, 160) + "…";
            return new QuestionSource(source.assetId(), source.blockId(), source.sortOrder(), source.type(),
                    com.ieltspath.content.application.service.SourceText.words(text), excerpt, source.knowledgePointIds());
        }
    }
}
