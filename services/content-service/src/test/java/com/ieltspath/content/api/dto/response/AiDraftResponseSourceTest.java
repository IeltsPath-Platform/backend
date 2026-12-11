package com.ieltspath.content.api.dto.response;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.ieltspath.content.application.command.QuestionDraftRequest;
import com.ieltspath.content.domain.aggregate.AiDraft;
import com.ieltspath.content.domain.vo.DraftKind;
import com.ieltspath.content.domain.vo.DraftStatus;
import com.ieltspath.content.domain.vo.QuestionDifficulty;
import com.ieltspath.content.domain.vo.QuestionType;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/** The text a lesson draft was written from reaches its owner when the draft is opened, and no list carries it. */
class AiDraftResponseSourceTest {
    private final ObjectMapper json = new ObjectMapper().findAndRegisterModules();

    private AiDraft draft() throws Exception {
        var source = new QuestionDraftRequest.Source("PASSAGE", "The garden opens at nine every morning.", "hash");
        String request = json.writeValueAsString(new QuestionDraftRequest(UUID.randomUUID(), QuestionType.FILL_IN_BLANK, 1,
                QuestionDifficulty.MEDIUM, null, UUID.randomUUID(), null, UUID.randomUUID(), source));
        return new AiDraft(UUID.randomUUID(), DraftKind.QUESTIONS, DraftStatus.READY, UUID.randomUUID(), request,
                "{\"items\":[]}", null, null, null, Instant.now(), null, Instant.now(), null, null, null);
    }

    @Test
    void aListEntryOmitsTheSourceTextAndKeepsTheRest() throws Exception {
        var request = AiDraftResponse.summary(draft(), json).request();

        assertThat(request.path("source").has("text")).isFalse();
        assertThat(request.path("source").path("type").asText()).isEqualTo("PASSAGE");
        assertThat(request.path("sourceAssetId").asText()).isNotBlank();
    }

    @Test
    void theDraftOpenedByItsOwnerCarriesTheSourceText() throws Exception {
        var request = AiDraftResponse.from(draft(), json).request();

        assertThat(request.path("source").path("text").asText()).isEqualTo("The garden opens at nine every morning.");
    }
}
