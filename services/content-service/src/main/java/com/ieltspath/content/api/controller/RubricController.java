package com.ieltspath.content.api.controller;

import com.ieltspath.content.application.usecase.ManageRubricsUseCase;
import com.ieltspath.content.api.dto.response.RubricVersionResponse;
import com.ieltspath.content.domain.aggregate.Rubric;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/content")
public class RubricController {
    private final ManageRubricsUseCase rubrics;

    public RubricController(ManageRubricsUseCase rubrics) { this.rubrics = rubrics; }

    /** Examiner read surface exposes only the currently active public rubric. */
    @GetMapping("/rubrics")
    @PreAuthorize("hasAnyRole('CONTENT_AUTHOR', 'EXAMINER')")
    public List<RubricResponse> active(@RequestParam("task") String task) {
        return rubrics.active(task).stream().map(rubric -> RubricResponse.from(rubric, false)).toList();
    }

    @GetMapping("/admin/rubrics")
    @PreAuthorize("hasRole('CONTENT_AUTHOR')")
    public List<RubricResponse> drafts(@RequestParam("task") String task) {
        return rubrics.drafts(task).stream().map(RubricResponse::from).toList();
    }

    /** All versions of one rubric code, retired included, so the next draft number is never a reused one. */
    @GetMapping("/admin/rubrics/versions")
    @PreAuthorize("hasRole('CONTENT_AUTHOR')")
    public List<RubricVersionResponse> versions(@RequestParam("code") String code) {
        return rubrics.versions(code).stream().map(RubricVersionResponse::from).toList();
    }

    @PostMapping("/admin/rubrics")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasRole('CONTENT_AUTHOR')")
    public RubricResponse create(@Valid @RequestBody RubricRequest request) {
        return RubricResponse.from(rubrics.create(request.code(), request.task(), request.version(), request.sourceNote(),
                request.systemPrompt(),
                request.criteria().stream().map(CriterionRequest::toDomain).toList(),
                request.examples().stream().map(ExampleRequest::toDomain).toList()));
    }

    @GetMapping("/admin/rubrics/{code}/{version}")
    @PreAuthorize("hasRole('CONTENT_AUTHOR')")
    public RubricResponse authorVersion(@PathVariable("code") String code, @PathVariable("version") int version) {
        return RubricResponse.from(rubrics.authorVersion(code, version));
    }

    @PutMapping("/admin/rubrics/{code}/{version}")
    @PreAuthorize("hasRole('CONTENT_AUTHOR')")
    public RubricResponse update(@PathVariable("code") String code, @PathVariable("version") int version,
                                 @Valid @RequestBody RubricRequest request) {
        if (!code.equals(request.code()) || version != request.version()) {
            throw new IllegalArgumentException("Mã và phiên bản rubric trong nội dung phải khớp với đường dẫn");
        }
        return RubricResponse.from(rubrics.updateDraft(code, version, request.task(), request.sourceNote(),
                request.systemPrompt(),
                request.criteria().stream().map(CriterionRequest::toDomain).toList(),
                request.examples().stream().map(ExampleRequest::toDomain).toList()));
    }

    @PostMapping("/admin/rubrics/{code}/{version}/activate")
    @PreAuthorize("hasRole('CONTENT_AUTHOR')")
    public RubricResponse activate(@PathVariable("code") String code, @PathVariable("version") int version) {
        return RubricResponse.from(rubrics.activate(code, version));
    }

    public record RubricRequest(@NotBlank String code, @NotBlank String task, @Min(1) int version,
                                @NotBlank String sourceNote, @jakarta.validation.constraints.Size(max = 4000) String systemPrompt,
                                @NotEmpty List<@Valid CriterionRequest> criteria,
                                List<@Valid ExampleRequest> examples) {
        public RubricRequest(String code, String task, int version, String sourceNote,
                             List<CriterionRequest> criteria, List<ExampleRequest> examples) {
            this(code, task, version, sourceNote, null, criteria, examples);
        }
        public RubricRequest {
            if (examples == null) examples = List.of();
        }
    }

    public record CriterionRequest(@NotBlank String code, @NotBlank String name, @NotBlank String description,
                                   @Min(1) int sortOrder, @NotEmpty List<@Valid BandDescriptorRequest> bandDescriptors) {
        Rubric.Criterion toDomain() {
            return new Rubric.Criterion(code, name, description, sortOrder,
                    bandDescriptors.stream().map(BandDescriptorRequest::toDomain).toList());
        }
    }

    public record BandDescriptorRequest(@DecimalMin("0.0") @DecimalMax("9.0") @NotNull Double band,
                                        @NotBlank String descriptor) {
        Rubric.BandDescriptor toDomain() { return new Rubric.BandDescriptor(band, descriptor); }
    }

    public record ExampleRequest(@DecimalMin("0.0") @DecimalMax("9.0") @NotNull Double band,
                                 @NotBlank String prompt, @NotBlank String essay, @NotBlank String commentary) {
        Rubric.Example toDomain() { return new Rubric.Example(band, prompt, essay, commentary); }
    }

    public record RubricResponse(String code, String task, int version, String status, String sourceNote,
                                  String systemPrompt,
                                  List<CriterionResponse> criteria, List<Rubric.Example> examples) {
        public RubricResponse(String code, String task, int version, String status, String sourceNote,
                              List<CriterionResponse> criteria, List<Rubric.Example> examples) {
            this(code, task, version, status, sourceNote, null, criteria, examples);
        }
        static RubricResponse from(Rubric rubric) {
            return from(rubric, true);
        }
        static RubricResponse from(Rubric rubric, boolean includeSystemPrompt) {
            return new RubricResponse(rubric.code(), rubric.task(), rubric.version(), rubric.status(),
                    rubric.sourceNote(), includeSystemPrompt ? rubric.systemPrompt() : null,
                    rubric.criteria().stream().map(CriterionResponse::from).toList(),
                    rubric.examples());
        }
    }

    /** Public and authoring rubrics keep the domain fields they exposed before internal sub-KP mapping. */
    public record CriterionResponse(String code, String name, String description, int sortOrder,
                                    List<Rubric.BandDescriptor> bandDescriptors, java.util.UUID knowledgePointId) {
        static CriterionResponse from(Rubric.Criterion criterion) {
            return new CriterionResponse(criterion.code(), criterion.name(), criterion.description(),
                    criterion.sortOrder(), criterion.bandDescriptors(), criterion.knowledgePointId());
        }
    }
}
