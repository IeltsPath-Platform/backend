package com.ieltspath.content.api.controller;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.ieltspath.commonsecurity.currentuser.CurrentUserProvider;
import com.ieltspath.content.api.exception.GlobalExceptionHandler;
import com.ieltspath.content.application.result.SectionQuestionDraftDetail;
import com.ieltspath.content.application.usecase.SectionQuestionDraftReviewUseCase;
import com.ieltspath.content.domain.aggregate.AiDraft;
import com.ieltspath.content.domain.vo.DraftKind;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class SectionQuestionDraftReviewControllerTest {
    private final SectionQuestionDraftReviewUseCase review = mock(SectionQuestionDraftReviewUseCase.class);
    private final CurrentUserProvider currentUser = mock(CurrentUserProvider.class);
    private final UUID author = UUID.randomUUID();
    private final UUID draftId = UUID.randomUUID();
    private final UUID itemId = UUID.randomUUID();
    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        when(currentUser.requireUserId()).thenReturn(author);
        mockMvc = MockMvcBuilders.standaloneSetup(new SectionQuestionDraftReviewController(review, currentUser,
                new ObjectMapper().findAndRegisterModules())).setControllerAdvice(new GlobalExceptionHandler()).build();
    }

    private AiDraft draft() {
        return AiDraft.manual(DraftKind.SECTION_QUESTIONS, author, "{\"items\":[{\"stem\":\"Q\"}],\"rejected\":[]}",
                Instant.parse("2026-12-11T00:00:00Z"));
    }

    private JsonNode patched(String body) throws Exception {
        when(review.editItem(eq(author), eq(draftId), eq(itemId), eq(3), any())).thenReturn(draft());
        mockMvc.perform(patch("/api/content/admin/ai-drafts/section-questions/{draftId}/items/{itemId}", draftId, itemId)
                .contentType("application/json").content(body)).andExpect(status().isOk());
        ArgumentCaptor<JsonNode> sent = ArgumentCaptor.forClass(JsonNode.class);
        verify(review).editItem(eq(author), eq(draftId), eq(itemId), eq(3), sent.capture());
        return sent.getValue();
    }

    @Test
    void aPointSentAsNullRemovesItAndIsToldFromAPointNotSent() throws Exception {
        JsonNode cleared = patched("{\"revision\":3,\"knowledgePointId\":null}");

        assertThat(cleared.has("knowledgePointId")).isTrue();
        assertThat(cleared.get("knowledgePointId").isNull()).isTrue();
    }

    @Test
    void fieldsThatAreNotSentAreNotInThePatch() throws Exception {
        JsonNode sent = patched("{\"revision\":3,\"explanation\":\"A clearer explanation.\"}");

        assertThat(sent.has("knowledgePointId")).isFalse();
        assertThat(sent.has("stem")).isFalse();
        assertThat(sent.has("correct")).isFalse();
        assertThat(sent.has("accepted")).isFalse();
        assertThat(sent.get("explanation").asText()).isEqualTo("A clearer explanation.");
    }

    @Test
    void aPointSentAsAnIdIsPassedOn() throws Exception {
        UUID point = UUID.randomUUID();

        assertThat(patched("{\"revision\":3,\"knowledgePointId\":\"" + point + "\"}").get("knowledgePointId").asText())
                .isEqualTo(point.toString());
    }

    @Test
    void theDraftComesWithThePointsAQuestionMayBeLinkedTo() throws Exception {
        UUID point = UUID.randomUUID();
        when(review.detail(author, draftId)).thenReturn(new SectionQuestionDraftDetail(draft(), false, "OK",
                List.of(new SectionQuestionDraftDetail.PointOption(point, "R_SKIM", "Skimming"))));

        mockMvc.perform(get("/api/content/admin/ai-drafts/section-questions/{draftId}", draftId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.sectionState").value("OK"))
                .andExpect(jsonPath("$.knowledgePointOptions[0].id").value(point.toString()))
                .andExpect(jsonPath("$.knowledgePointOptions[0].name").value("Skimming"));
    }
}
