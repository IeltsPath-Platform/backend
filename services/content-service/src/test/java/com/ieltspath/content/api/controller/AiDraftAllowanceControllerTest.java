package com.ieltspath.content.api.controller;

import com.ieltspath.commonsecurity.currentuser.CurrentUserProvider;
import com.ieltspath.content.application.result.AiDraftAllowanceResult;
import com.ieltspath.content.application.usecase.GetAiDraftAllowanceUseCase;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.util.UUID;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** The JSON of the allowance stays {@code {limit, used, remaining}}. */
class AiDraftAllowanceControllerTest {
    private final GetAiDraftAllowanceUseCase allowance = mock(GetAiDraftAllowanceUseCase.class);
    private final CurrentUserProvider currentUser = mock(CurrentUserProvider.class);
    private final MockMvc mvc = MockMvcBuilders.standaloneSetup(new AiDraftAllowanceController(allowance, currentUser))
            .build();

    @Test
    void anAuthorSeesTheLimitWhatIsUsedAndWhatIsLeft() throws Exception {
        UUID author = UUID.randomUUID();
        when(currentUser.requireUserId()).thenReturn(author);
        when(allowance.execute(author)).thenReturn(new AiDraftAllowanceResult(20, 7, 13));

        mvc.perform(get("/api/content/admin/ai-drafts/allowance")).andExpect(status().isOk())
                .andExpect(jsonPath("$.limit").value(20)).andExpect(jsonPath("$.used").value(7))
                .andExpect(jsonPath("$.remaining").value(13));
    }
}
