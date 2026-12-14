package com.ieltspath.content.application.result;

import com.ieltspath.content.domain.aggregate.AiDraft;

import java.util.List;
import java.util.UUID;

/** A section draft with the state of its section and source, and the knowledge points a question may be linked to. */
public record SectionQuestionDraftDetail(AiDraft draft, boolean sourceChanged, String sectionState,
                                         List<PointOption> knowledgePointOptions) {
    public record PointOption(UUID id, String code, String name) {}

    public SectionQuestionDraftDetail {
        knowledgePointOptions = knowledgePointOptions == null ? List.of() : List.copyOf(knowledgePointOptions);
    }
}
