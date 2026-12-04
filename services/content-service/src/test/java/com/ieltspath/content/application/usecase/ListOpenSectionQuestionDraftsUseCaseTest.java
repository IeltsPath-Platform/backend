package com.ieltspath.content.application.usecase;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.ieltspath.content.domain.aggregate.AiDraft;
import com.ieltspath.content.domain.repository.AiDraftRepository;
import com.ieltspath.content.domain.vo.DraftKind;
import com.ieltspath.content.domain.vo.DraftStatus;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class ListOpenSectionQuestionDraftsUseCaseTest {
    private final AiDraftRepository drafts = mock(AiDraftRepository.class);
    private final ListOpenSectionQuestionDraftsUseCase useCase =
            new ListOpenSectionQuestionDraftsUseCase(drafts, new ObjectMapper());
    private final UUID author = UUID.randomUUID();
    private final UUID version = UUID.randomUUID();

    private AiDraft draft(DraftStatus status, String requestJson) {
        return new AiDraft(UUID.randomUUID(), DraftKind.SECTION_QUESTIONS, status, author, requestJson, null, null, null,
                null, Instant.now(), null, null, null, null, null);
    }

    @Test
    void keepsTheOpenDraftsOfTheVersionAndNothingElse() {
        AiDraft queued = draft(DraftStatus.QUEUED, "{\"versionId\":\"" + version + "\"}");
        AiDraft ready = draft(DraftStatus.READY, "{\"versionId\":\"" + version + "\"}");
        AiDraft finished = draft(DraftStatus.APPROVED, "{\"versionId\":\"" + version + "\"}");
        AiDraft otherVersion = draft(DraftStatus.QUEUED, "{\"versionId\":\"" + UUID.randomUUID() + "\"}");
        AiDraft unreadable = draft(DraftStatus.QUEUED, "not json");
        when(drafts.findByRequester(eq(author), eq(DraftKind.SECTION_QUESTIONS), isNull(), eq(0), anyInt()))
                .thenReturn(List.of(queued, ready, finished, otherVersion, unreadable));

        assertEquals(List.of(queued, ready), useCase.execute(author, version));
    }
}
