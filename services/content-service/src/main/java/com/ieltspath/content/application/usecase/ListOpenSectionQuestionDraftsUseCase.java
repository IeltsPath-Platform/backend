package com.ieltspath.content.application.usecase;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.ieltspath.content.domain.aggregate.AiDraft;
import com.ieltspath.content.domain.repository.AiDraftRepository;
import com.ieltspath.content.domain.vo.DraftKind;
import com.ieltspath.content.domain.vo.DraftStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

/** The author's section question drafts of one version that are still queued, being generated or ready to review. */
@Service
public class ListOpenSectionQuestionDraftsUseCase {
    private static final int MAX_DRAFTS = 100;

    private final AiDraftRepository drafts;
    private final ObjectMapper json;

    public ListOpenSectionQuestionDraftsUseCase(AiDraftRepository drafts, ObjectMapper json) {
        this.drafts = drafts;
        this.json = json;
    }

    @Transactional(readOnly = true)
    public List<AiDraft> execute(UUID author, UUID versionId) {
        return drafts.findByRequester(author, DraftKind.SECTION_QUESTIONS, null, 0, MAX_DRAFTS).stream()
                .filter(draft -> draft.getStatus() == DraftStatus.QUEUED || draft.getStatus() == DraftStatus.GENERATING
                        || draft.getStatus() == DraftStatus.READY)
                .filter(draft -> versionId.toString().equals(read(draft).path("versionId").asText()))
                .toList();
    }

    private JsonNode read(AiDraft draft) {
        try {
            return json.readTree(draft.getRequestJson());
        } catch (Exception invalid) {
            return json.createObjectNode();
        }
    }
}
