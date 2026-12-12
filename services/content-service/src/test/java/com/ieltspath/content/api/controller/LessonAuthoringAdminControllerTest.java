package com.ieltspath.content.api.controller;

import com.ieltspath.commonsecurity.config.CommonSecurityAutoConfiguration;
import com.ieltspath.content.application.result.LessonAuthoringResult;
import com.ieltspath.content.application.usecase.LessonAuthoringUseCase;
import com.ieltspath.content.application.usecase.CodeSettingsUseCases;
import com.ieltspath.content.application.usecase.LessonQuestionSourcesUseCase;
import com.ieltspath.content.application.port.LessonSourceStore;
import com.ieltspath.content.domain.exception.*;
import com.ieltspath.content.domain.vo.LessonStatus;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(controllers = LessonAuthoringAdminController.class, properties = "spring.cloud.config.enabled=false")
@Import({CommonSecurityAutoConfiguration.class, com.ieltspath.content.api.exception.GlobalExceptionHandler.class})
class LessonAuthoringAdminControllerTest {
    private static final byte[] KEY = new byte[32];
    static { java.util.Arrays.fill(KEY, (byte) 7); }
    @org.springframework.test.context.DynamicPropertySource
    static void auth(org.springframework.test.context.DynamicPropertyRegistry registry) {
        registry.add("app.auth.internal-jwt-secret", () -> java.util.Base64.getEncoder().encodeToString(KEY));
        registry.add("app.auth.internal-jwt-issuer", () -> "urn:code-base:api-gateway");
    }
    @Autowired MockMvc mvc;
    @MockitoBean LessonAuthoringUseCase authoring;
    @MockitoBean CodeSettingsUseCases codeSettings;
    @MockitoBean LessonQuestionSourcesUseCase questionSources;
    private final UUID lessonId = UUID.randomUUID();

    @Test @WithMockUser(roles="CUSTOMER") void customerIsForbidden() throws Exception {
        mvc.perform(post("/api/content/admin/lessons/{id}/blocks", lessonId).contentType(MediaType.APPLICATION_JSON)
                .content("{\"blockType\":\"TEXT\",\"textContent\":\"text\"}"))
                .andExpect(status().isForbidden());
        verifyNoInteractions(authoring);
    }

    @Test @WithMockUser(roles="CONTENT_AUTHOR") void contentAuthorCanCreateLesson() throws Exception {
        LessonAuthoringResult result = new LessonAuthoringResult(lessonId, UUID.randomUUID(), "L", "Lesson", null,
                null, null, 0, LessonStatus.DRAFT, Instant.now(), Instant.now(), List.of(), List.of());
        when(codeSettings.createLesson(any(), eq(""), eq("Lesson"), any(), any(), any(), any())).thenReturn(result);
        mvc.perform(post("/api/content/admin/topics/{topicId}/lessons", UUID.randomUUID())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"code\":\"\",\"title\":\"Lesson\"}"))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.id").value(lessonId.toString()));
    }

    @Test @WithMockUser(roles="CONTENT_AUTHOR") void anAuthorPastesAPassageIntoALesson() throws Exception {
        LessonAuthoringResult result = new LessonAuthoringResult(lessonId, UUID.randomUUID(), "L", "Lesson", null,
                null, null, 0, LessonStatus.DRAFT, Instant.now(), Instant.now(), List.of(), List.of());
        when(authoring.addPassage(lessonId, "A passage to read.", null)).thenReturn(result);

        mvc.perform(post("/api/content/admin/lessons/{id}/passages", lessonId).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"text\":\"A passage to read.\"}"))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.id").value(lessonId.toString()));
    }

    @Test @WithMockUser(roles="CONTENT_AUTHOR") void aBlankOrTooLongPassageIsRefusedBeforeAnythingIsStored() throws Exception {
        mvc.perform(post("/api/content/admin/lessons/{id}/passages", lessonId).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"text\":\"   \"}"))
                .andExpect(status().isBadRequest());
        mvc.perform(post("/api/content/admin/lessons/{id}/passages", lessonId).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"text\":\"" + "x".repeat(50_001) + "\"}"))
                .andExpect(status().isBadRequest());
        verify(authoring, never()).addPassage(any(), any(), any());
    }

    @Test @WithMockUser(roles="CONTENT_AUTHOR") void anAuthorAddsARecordingWithItsTranscriptToALesson() throws Exception {
        LessonAuthoringResult result = new LessonAuthoringResult(lessonId, UUID.randomUUID(), "L", "Lesson", null,
                null, null, 0, LessonStatus.DRAFT, Instant.now(), Instant.now(), List.of(), List.of());
        UUID point = UUID.randomUUID();
        when(authoring.addAudio(lessonId, "content-audio/a/b.mp3", 61, "My name is Lan.", List.of(point))).thenReturn(result);

        mvc.perform(post("/api/content/admin/lessons/{id}/audio", lessonId).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"mediaReference\":\"content-audio/a/b.mp3\",\"durationSeconds\":61,\"transcript\":\"My name is Lan.\",\"knowledgePointIds\":[\"" + point + "\"]}"))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.id").value(lessonId.toString()));
        mvc.perform(post("/api/content/admin/lessons/{id}/audio", lessonId).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"mediaReference\":\"content-audio/a/b.mp3\",\"durationSeconds\":61,\"transcript\":\" \"}"))
                .andExpect(status().isBadRequest());
        verify(authoring, times(1)).addAudio(any(), any(), anyInt(), any(), any());
    }

    @Test @WithMockUser(roles="CUSTOMER") void aCustomerCannotPasteAPassageOrReadTheSources() throws Exception {
        mvc.perform(post("/api/content/admin/lessons/{id}/audio", lessonId).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"mediaReference\":\"a/b.mp3\",\"durationSeconds\":61,\"transcript\":\"Text\"}"))
                .andExpect(status().isForbidden());
        mvc.perform(post("/api/content/admin/lessons/{id}/passages", lessonId).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"text\":\"A passage.\"}")).andExpect(status().isForbidden());
        mvc.perform(get("/api/content/admin/lessons/{id}/question-sources", lessonId)).andExpect(status().isForbidden());
        verifyNoInteractions(authoring, questionSources);
    }

    @Test @WithMockUser(roles="CONTENT_AUTHOR") void theSourcesComeWithAnExcerptAndTheKindOfSourceEachPointNeeds() throws Exception {
        UUID asset = UUID.randomUUID();
        UUID block = UUID.randomUUID();
        UUID point = UUID.randomUUID();
        String text = "word ".repeat(100).strip();
        when(questionSources.execute(lessonId)).thenReturn(new LessonQuestionSourcesUseCase.Sources(
                List.of(new LessonSourceStore.Source(asset, block, 2, "PASSAGE", text, List.of(point))),
                List.of(new LessonQuestionSourcesUseCase.PointSource(point, "PASSAGE", null), new LessonQuestionSourcesUseCase.PointSource(UUID.randomUUID(), null, null))));

        mvc.perform(get("/api/content/admin/lessons/{id}/question-sources", lessonId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.sources[0].assetId").value(asset.toString()))
                .andExpect(jsonPath("$.sources[0].type").value("PASSAGE"))
                .andExpect(jsonPath("$.sources[0].words").value(100))
                .andExpect(jsonPath("$.sources[0].knowledgePointIds[0]").value(point.toString()))
                .andExpect(jsonPath("$.sources[0].excerpt").value(org.hamcrest.Matchers.endsWith("…")))
                .andExpect(jsonPath("$.points[0].knowledgePointId").value(point.toString()))
                .andExpect(jsonPath("$.points[0].sourceType").value("PASSAGE"))
                .andExpect(jsonPath("$.points[1].sourceType").doesNotExist());
    }

    @Test @WithMockUser(roles="CONTENT_AUTHOR") void exposesStableAuthoringErrorCodes() throws Exception {
        when(authoring.addBlock(any(), any(), any(), any(), any(), any(), any(), any()))
                .thenThrow(new LessonBlockInvalidException("Invalid block fields"));
        when(authoring.publish(any())).thenThrow(new LessonNotPublishableException(List.of("LESSON_HAS_NO_ACTIVE_KP")));
        doThrow(new LessonExerciseLockedException()).when(authoring).deleteBlock(any(), any());
        doThrow(new LessonSortConflictException()).when(authoring).reorderBlocks(any(), any());

        mvc.perform(post("/api/content/admin/lessons/{id}/blocks", lessonId).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"blockType\":\"TEXT\",\"textContent\":\"text\"}"))
                .andExpect(status().isUnprocessableEntity()).andExpect(jsonPath("$.details.code").value("LESSON_BLOCK_INVALID"));
        mvc.perform(post("/api/content/admin/lessons/{id}/publish", lessonId))
                .andExpect(status().isUnprocessableEntity()).andExpect(jsonPath("$.details.code").value("LESSON_NOT_PUBLISHABLE"));
        mvc.perform(delete("/api/content/admin/lessons/{id}/blocks/{blockId}", lessonId, UUID.randomUUID()))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.details.code").value("LESSON_EXERCISE_LOCKED"));
        mvc.perform(put("/api/content/admin/lessons/{id}/blocks/order", lessonId).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"blockIds\":[\"" + UUID.randomUUID() + "\"]}"))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.details.code").value("LESSON_SORT_CONFLICT"));
    }
}
