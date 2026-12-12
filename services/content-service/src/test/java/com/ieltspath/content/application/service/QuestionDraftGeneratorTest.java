package com.ieltspath.content.application.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.ieltspath.content.application.command.QuestionDraftRequest;
import com.ieltspath.content.application.port.ContentGenerationException;
import com.ieltspath.content.application.port.ContentGenerationPort;
import com.ieltspath.content.application.result.GenerationOutcome;
import com.ieltspath.content.application.result.GenerationReply;
import com.ieltspath.content.application.result.SectionQuestionRules;
import com.ieltspath.content.domain.vo.Skill;
import com.ieltspath.content.domain.aggregate.AiDraft;
import com.ieltspath.content.domain.aggregate.ErrorType;
import com.ieltspath.content.domain.aggregate.KnowledgePoint;
import com.ieltspath.content.domain.repository.ErrorTypeRepository;
import com.ieltspath.content.domain.repository.KnowledgePointRepository;
import com.ieltspath.content.domain.repository.KnowledgePrerequisiteRepository;
import com.ieltspath.content.domain.vo.CefrLevel;
import com.ieltspath.content.domain.vo.ContentStatus;
import com.ieltspath.content.domain.vo.DraftKind;
import com.ieltspath.content.domain.vo.DraftStatus;
import com.ieltspath.content.domain.vo.QuestionDifficulty;
import com.ieltspath.content.domain.vo.QuestionType;
import com.ieltspath.content.infrastructure.config.ContentAiProperties;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class QuestionDraftGeneratorTest {

    private final ObjectMapper json = new ObjectMapper();
    private final UUID kpId = UUID.randomUUID();
    private final KnowledgePoint point = mock(KnowledgePoint.class);
    private List<KnowledgePoint> prerequisites = List.of();

    @Test
    void keepsUsableItemsAndRecordsWhyTheOthersWereDropped() throws Exception {
        String reply = "{\"items\":["
                + "{\"stem\":\"Q1\",\"explanation\":\"E\",\"options\":[{\"optionKey\":\"A\",\"content\":\"x\"},"
                + "{\"optionKey\":\"B\",\"content\":\"y\"}],\"correct\":\"A\"},"
                + "{\"stem\":\"Q2\",\"explanation\":\"E\",\"correct\":\"Z\",\"options\":[{\"optionKey\":\"A\",\"content\":\"x\"},"
                + "{\"optionKey\":\"B\",\"content\":\"y\"}]}]}";
        GenerationOutcome outcome = generator(reply).generate(draft(QuestionType.MULTIPLE_CHOICE, 2));

        JsonNode result = json.readTree(outcome.resultJson());
        assertEquals(1, result.path("items").size());
        assertEquals("CORRECT_NOT_AN_OPTION", result.path("rejected").get(0).path("reason").asText());
        assertEquals("CHOICE", result.path("items").get(0).path("answerSpec").path("type").asText());
        assertEquals(QuestionDraftPromptBuilder.VERSION, outcome.promptVersion());
    }

    @Test
    void replyWithoutAnyUsableItemFailsTheDraft() throws Exception {
        ContentGenerationException failure = assertThrows(ContentGenerationException.class,
                () -> generator("{\"items\":[{\"stem\":\"\"}]}").generate(draft(QuestionType.MULTIPLE_CHOICE, 1)));
        assertEquals(ContentGenerationException.INVALID_REPLY, failure.code());
    }

    @Test
    void replyThatIsNotJsonFailsWithoutEchoingIt() throws Exception {
        ContentGenerationException failure = assertThrows(ContentGenerationException.class,
                () -> generator("no json here").generate(draft(QuestionType.MULTIPLE_CHOICE, 1)));
        assertEquals(ContentGenerationException.INVALID_REPLY, failure.code());
        assertFalse(failure.getMessage().contains("no json"));
    }

    @Test
    void dropsAStemTheKnowledgePointHasAndOneRepeatedInTheSameReply() throws Exception {
        String reply = "{\"items\":["
                + item("Already   in the bank") + "," + item("Fresh one") + "," + item("FRESH ONE") + "]}";

        GenerationOutcome outcome = generator(reply, "already in the bank").generate(
                draft(QuestionType.MULTIPLE_CHOICE, 5));

        JsonNode result = json.readTree(outcome.resultJson());
        assertEquals(1, result.path("items").size());
        assertEquals("Fresh one", result.path("items").get(0).path("stem").asText());
        assertEquals(List.of("DUPLICATE_STEM", "DUPLICATE_STEM"), List.of(
                result.path("rejected").get(0).path("reason").asText(),
                result.path("rejected").get(1).path("reason").asText()));
    }

    @Test
    void keepsTwoChoiceQuestionsWithTheSameStemWhenTheirCorrectOptionsDiffer() throws Exception {
        String stem = "Which sentence is correct?";
        String reply = "{\"items\":[" + sentence(stem, "She has gone.") + "," + sentence(stem, "They were late.") + ","
                + sentence(stem, "she has gone") + "]}";

        JsonNode result = json.readTree(generator(reply, stem.replace("sentence", "answer"))
                .generate(draft(QuestionType.MULTIPLE_CHOICE, 5)).resultJson());

        assertEquals(2, result.path("items").size());
        assertEquals("DUPLICATE_STEM", result.path("rejected").get(0).path("reason").asText());
    }

    private static String sentence(String stem, String correct) {
        return "{\"stem\":\"" + stem + "\",\"explanation\":\"E\",\"options\":[{\"optionKey\":\"A\",\"content\":\"" + correct
                + "\"},{\"optionKey\":\"B\",\"content\":\"Wrong one\"}],\"correct\":\"A\"}";
    }

    @Test
    void aWrongOptionNamingAnUnknownCodeLosesTheLabelAndKeepsTheQuestion() throws Exception {
        String reply = "{\"items\":[{\"stem\":\"Q1\",\"explanation\":\"E\",\"options\":[{\"optionKey\":\"A\",\"content\":\"x\"},"
                + "{\"optionKey\":\"B\",\"content\":\"y\"}],\"correct\":\"A\",\"distractors\":{\"B\":\"MADE_UP\"}}]}";

        GenerationOutcome outcome = generator(reply, List.of(errorType("KNOWN_CODE"))).generate(
                draft(QuestionType.MULTIPLE_CHOICE, 1));

        JsonNode result = json.readTree(outcome.resultJson());
        assertEquals(1, result.path("items").size());
        assertEquals(0, result.path("rejected").size());
        assertFalse(result.path("items").get(0).path("answerSpec").has("distractors"));
    }

    @Test
    void aWrongOptionNamingAnApprovedCodeKeepsItsLabel() throws Exception {
        String reply = "{\"items\":[{\"stem\":\"Q1\",\"explanation\":\"E\",\"options\":[{\"optionKey\":\"A\",\"content\":\"x\"},"
                + "{\"optionKey\":\"B\",\"content\":\"y\"}],\"correct\":\"A\",\"distractors\":{\"B\":\"KNOWN_CODE\"}}]}";

        GenerationOutcome outcome = generator(reply, List.of(errorType("KNOWN_CODE"))).generate(
                draft(QuestionType.MULTIPLE_CHOICE, 1));

        JsonNode result = json.readTree(outcome.resultJson());
        assertEquals("KNOWN_CODE", result.path("items").get(0).path("answerSpec").path("distractors").path("B").asText());
    }

    @Test
    void thePromptNamesTheApprovedCodesTheModelMayUse() throws Exception {
        AtomicReference<String> prompt = new AtomicReference<>();
        ContentGenerationPort model = sent -> {
            prompt.set(sent);
            return new GenerationReply("{\"items\":[{\"stem\":\"\"}]}", "m-1");
        };
        assertThrows(ContentGenerationException.class, () -> generator(model, List.of(errorType("KNOWN_CODE")))
                .generate(draft(QuestionType.MULTIPLE_CHOICE, 1)));

        assertTrue(prompt.get().contains("- KNOWN_CODE: Known name"), prompt.get());
    }

    private static final String PASSAGE = "The garden opens at nine every morning and closes at five. "
            + "Visitors may bring a picnic, but dogs must stay on a lead near the pond.";

    private static String sourceItem(String stem, String answer, String evidence) {
        return "{\"stem\":\"" + stem + "\",\"explanation\":\"Nguồn nói rõ điều này.\",\"accepted\":[\"" + answer
                + "\"],\"evidence\":\"" + evidence + "\"}";
    }

    @Test
    void aDraftWithASourceIsWrittenFromTheSourceAndKeepsTheEvidence() throws Exception {
        AtomicReference<String> prompt = new AtomicReference<>();
        ContentGenerationPort model = sent -> {
            prompt.set(sent);
            return new GenerationReply("{\"items\":[" + sourceItem("When does the garden open? ______", "nine",
                    "opens at nine every morning") + "," + sourceItem("What must dogs stay on? ______", "a lead",
                    "dogs must go on a leash") + "]}", "m-1");
        };

        GenerationOutcome outcome = generator(model, List.of()).generate(sourceDraft(QuestionType.FILL_IN_BLANK, 2));

        JsonNode result = json.readTree(outcome.resultJson());
        assertEquals(2, result.path("requested").asInt());
        assertEquals(1, result.path("items").size());
        assertEquals("opens at nine every morning", result.path("items").get(0).path("evidence").asText());
        assertEquals("EVIDENCE_NOT_IN_SOURCE", result.path("rejected").get(0).path("reason").asText());
        assertEquals(SourceQuestionPromptBuilder.VERSION, outcome.promptVersion());
        assertTrue(prompt.get().contains("opens at nine every morning"), "the source reaches the model");
        assertTrue(prompt.get().contains("Paraphrase: Finding the same idea in other words."), "so does the point to practise");
    }

    @Test
    void aDraftWithASourceFailsWhenNoQuestionIsUsable() throws Exception {
        ContentGenerationException failure = assertThrows(ContentGenerationException.class,
                () -> generator("{\"items\":[" + sourceItem("When does the garden open? ______", "nine", "invented words here") + "]}")
                        .generate(sourceDraft(QuestionType.FILL_IN_BLANK, 1)));

        assertEquals("NO_USABLE_ITEMS", failure.code());
    }

    @Test
    void aDraftWithoutASourceStillUsesTheKnowledgePointPrompt() throws Exception {
        AtomicReference<String> prompt = new AtomicReference<>();
        ContentGenerationPort model = sent -> {
            prompt.set(sent);
            return new GenerationReply("{\"items\":[" + item("Q1") + "]}", "m-1");
        };

        GenerationOutcome outcome = generator(model, List.of()).generate(draft(QuestionType.MULTIPLE_CHOICE, 1));

        assertEquals(QuestionDraftPromptBuilder.VERSION, outcome.promptVersion());
        assertFalse(prompt.get().contains("evidence"));
    }

    @Test
    void thePromptGivesTheLevelOfThePointAndOnlyTheActivePointsLearnedBefore() throws Exception {
        when(point.getCefrLevel()).thenReturn(CefrLevel.A2);
        prerequisites = List.of(learned("G2", "Second", ContentStatus.ACTIVE), learned("G3", "Retired", ContentStatus.INACTIVE),
                learned("G1", "First", ContentStatus.ACTIVE));
        AtomicReference<String> prompt = new AtomicReference<>();

        generator(sent -> {
            prompt.set(sent);
            return new GenerationReply("{\"items\":[" + item("Q1") + "]}", "m-1");
        }, List.of()).generate(draft(QuestionType.MULTIPLE_CHOICE, 1));

        assertTrue(prompt.get().contains("Trình độ CEFR: A2\n"), prompt.get());
        assertTrue(prompt.get().contains("- First\n- Second\n"), prompt.get());
        assertFalse(prompt.get().contains("Retired"));
    }

    @Test
    void aDraftWithASourceTellsTheModelTheLevelAndGoalOfThePoint() throws Exception {
        when(point.getCefrLevel()).thenReturn(CefrLevel.B1);
        when(point.getCanDo()).thenReturn("Match a paraphrase to the text.");
        AtomicReference<String> prompt = new AtomicReference<>();

        generator(sent -> {
            prompt.set(sent);
            return new GenerationReply("{\"items\":[" + sourceItem("When does the garden open? ______", "nine",
                    "opens at nine every morning") + "]}", "m-1");
        }, List.of()).generate(sourceDraft(QuestionType.FILL_IN_BLANK, 1));

        assertTrue(prompt.get().contains("Paraphrase: Finding the same idea in other words.\\nTrình độ CEFR: B1"
                + "\\nNgười học cần làm được: Match a paraphrase to the text."), prompt.get());
    }

    private static KnowledgePoint learned(String code, String name, ContentStatus status) {
        KnowledgePoint learned = mock(KnowledgePoint.class);
        when(learned.getCode()).thenReturn(code);
        when(learned.getName()).thenReturn(name);
        when(learned.getStatus()).thenReturn(status);
        return learned;
    }

    private AiDraft sourceDraft(QuestionType type, int count) throws Exception {
        var source = new QuestionDraftRequest.Source("PASSAGE", PASSAGE, "hash");
        QuestionDraftRequest request = new QuestionDraftRequest(kpId, type, count, QuestionDifficulty.MEDIUM, null,
                UUID.randomUUID(), null, UUID.randomUUID(), source);
        return new AiDraft(UUID.randomUUID(), DraftKind.QUESTIONS, DraftStatus.GENERATING, UUID.randomUUID(),
                json.writeValueAsString(request), null, null, null, null, Instant.now(), Instant.now(), null, null,
                null, null);
    }

    private static String item(String stem) {
        return "{\"stem\":\"" + stem + "\",\"explanation\":\"E\",\"options\":[{\"optionKey\":\"A\",\"content\":\"x\"},"
                + "{\"optionKey\":\"B\",\"content\":\"y\"}],\"correct\":\"A\"}";
    }

    private static ErrorType errorType(String code) {
        ErrorType type = mock(ErrorType.class);
        when(type.getCode()).thenReturn(code);
        when(type.getName()).thenReturn("Known name");
        return type;
    }

    private QuestionDraftGenerator generator(String modelReply, String... existingStems) {
        return generator(prompt -> new GenerationReply(modelReply, "m-1"), List.of(), existingStems);
    }

    private QuestionDraftGenerator generator(String modelReply, List<ErrorType> codes) {
        return generator(prompt -> new GenerationReply(modelReply, "m-1"), codes);
    }

    private QuestionDraftGenerator generator(ContentGenerationPort model, List<ErrorType> codes, String... existingStems) {
        KnowledgePointRepository points = mock(KnowledgePointRepository.class);
        when(point.getId()).thenReturn(kpId);
        when(point.getStatus()).thenReturn(ContentStatus.ACTIVE);
        when(point.getName()).thenReturn("Paraphrase");
        when(point.getSkill()).thenReturn(Skill.READING);
        when(point.getDescription()).thenReturn("Finding the same idea in other words.");
        when(points.findById(kpId)).thenReturn(Optional.of(point));
        KnowledgePrerequisiteRepository links = mock(KnowledgePrerequisiteRepository.class);
        List<UUID> linkedIds = List.of(UUID.randomUUID());
        when(links.findPrerequisiteIds(kpId)).thenReturn(linkedIds);
        when(points.findByIds(linkedIds)).thenReturn(prerequisites);
        ErrorTypeRepository errorTypes = mock(ErrorTypeRepository.class);
        when(errorTypes.findApprovedActive()).thenReturn(codes);
        com.ieltspath.content.application.port.QuestionStemReader stems =
                new com.ieltspath.content.application.port.FakeQuestionStemReader(id -> List.of(existingStems));
        return new QuestionDraftGenerator(model, points, links, errorTypes, stems, json, new ContentAiProperties(),
                new SectionQuestionRules(80, 20_000, 10, .8, .5, 3, 12, 400, 20));
    }

    private AiDraft draft(QuestionType type, int count) throws Exception {
        QuestionDraftRequest request = new QuestionDraftRequest(kpId, type, count, QuestionDifficulty.MEDIUM, null);
        return new AiDraft(UUID.randomUUID(), DraftKind.QUESTIONS, DraftStatus.GENERATING, UUID.randomUUID(),
                json.writeValueAsString(request), null, null, null, null, Instant.now(), Instant.now(), null, null,
                null, null);
    }
}
