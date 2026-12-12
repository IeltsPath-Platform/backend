package com.ieltspath.content.application;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.ieltspath.content.application.command.AddQuestionVersionCommand;
import com.ieltspath.content.application.command.CreateQuestionCommand;
import com.ieltspath.content.application.command.QuestionDraftItemPatch;
import com.ieltspath.content.application.command.QuestionDraftRequest;
import com.ieltspath.content.application.port.LessonSourceStore;
import com.ieltspath.content.application.port.QuestionStemReader;
import com.ieltspath.content.application.result.GenerationOutcome;
import com.ieltspath.content.application.result.GenerationReply;
import com.ieltspath.content.application.port.QuestionDraftLimits;
import com.ieltspath.content.application.result.QuestionResult;
import com.ieltspath.content.application.result.SectionQuestionRules;
import com.ieltspath.content.application.result.LessonSourceRules;
import com.ieltspath.content.application.service.QuestionDraftGenerator;
import com.ieltspath.content.application.usecase.AddQuestionVersionUseCase;
import com.ieltspath.content.application.usecase.ApproveQuestionDraftUseCase;
import com.ieltspath.content.application.usecase.CreateQuestionUseCase;
import com.ieltspath.content.application.usecase.EditDraftItemUseCase;
import com.ieltspath.content.application.usecase.RequestQuestionDraftUseCase;
import com.ieltspath.content.application.usecase.StartAiDraftUseCase;
import com.ieltspath.content.domain.aggregate.AiDraft;
import com.ieltspath.content.domain.aggregate.KnowledgePoint;
import com.ieltspath.content.domain.aggregate.Lesson;
import com.ieltspath.content.domain.aggregate.Question;
import com.ieltspath.content.domain.aggregate.LessonBlock;
import com.ieltspath.content.domain.entity.QuestionVersion;
import com.ieltspath.content.domain.exception.InvalidDraftItemException;
import com.ieltspath.content.domain.repository.AiDraftRepository;
import com.ieltspath.content.domain.repository.ErrorTypeRepository;
import com.ieltspath.content.domain.repository.KnowledgePointRepository;
import com.ieltspath.content.domain.repository.KnowledgePrerequisiteRepository;
import com.ieltspath.content.domain.repository.LessonAuthoringRepository;
import com.ieltspath.content.domain.repository.QuestionRepository;
import com.ieltspath.content.domain.vo.BlockType;
import com.ieltspath.content.domain.vo.CefrLevel;
import com.ieltspath.content.domain.vo.ContentStatus;
import com.ieltspath.content.domain.vo.DraftKind;
import com.ieltspath.content.domain.vo.DraftStatus;
import com.ieltspath.content.domain.vo.KnowledgePointKind;
import com.ieltspath.content.domain.vo.LessonStatus;
import com.ieltspath.content.domain.vo.QuestionDifficulty;
import com.ieltspath.content.domain.vo.QuestionType;
import com.ieltspath.content.domain.vo.Skill;
import com.ieltspath.content.infrastructure.config.ContentAiProperties;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** Short writing questions from the request to the lesson: every field of the manual form survives each step. */
class ShortWritingDraftFlowTest {

    private final ObjectMapper json = new ObjectMapper();
    private final UUID author = UUID.randomUUID();
    private final UUID lessonId = UUID.randomUUID();
    private final KnowledgePoint message = point("W40_SHORT_MESSAGE", KnowledgePointKind.STRATEGY, Skill.WRITING, CefrLevel.A2);
    private final KnowledgePoint grammar = point("G55_PATTERNS", KnowledgePointKind.GRAMMAR, Skill.ALL, CefrLevel.A2);
    private final KnowledgePointRepository points = mock(KnowledgePointRepository.class);
    private final AiDraftRepository drafts = mock(AiDraftRepository.class);
    private final Map<UUID, List<String>> bank = new HashMap<>();
    private final QuestionStemReader stems = new com.ieltspath.content.application.port.FakeQuestionStemReader(
            id -> bank.getOrDefault(id, List.of("Task: An old prompt about a birthday party.")));

    private static KnowledgePoint point(String code, KnowledgePointKind kind, Skill skill, CefrLevel level) {
        KnowledgePoint point = mock(KnowledgePoint.class);
        UUID id = UUID.randomUUID();
        when(point.getId()).thenReturn(id);
        when(point.getCode()).thenReturn(code);
        when(point.getName()).thenReturn("Name of " + code);
        when(point.getKind()).thenReturn(kind);
        when(point.getSkill()).thenReturn(skill);
        when(point.getCefrLevel()).thenReturn(level);
        when(point.getStatus()).thenReturn(ContentStatus.ACTIVE);
        return point;
    }

    private void knowPoints() {
        when(points.findById(message.getId())).thenReturn(Optional.of(message));
        when(points.findById(grammar.getId())).thenReturn(Optional.of(grammar));
        when(points.findByIds(any())).thenReturn(List.of(message, grammar));
    }

    private QuestionDraftRequest.ShortWriting settings() {
        return new QuestionDraftRequest.ShortWriting("PARAGRAPH", 25, 60, List.of(
                new QuestionDraftRequest.ShortWriting.Point(grammar.getId(), grammar.getCode(), grammar.getName()),
                new QuestionDraftRequest.ShortWriting.Point(message.getId(), message.getCode(), message.getName())));
    }

    private QuestionDraftRequest request(UUID blockId, int count) {
        return new QuestionDraftRequest(message.getId(), QuestionType.ESSAY, count, QuestionDifficulty.MEDIUM, null,
                lessonId, blockId, null, null, settings(), Skill.WRITING);
    }

    private static String reply(String stem, String checklist) {
        return "{\"items\":[{\"stem\":\"" + stem + "\",\"hint\":\"Nói rõ thời gian.\","
                + "\"explanation\":\"Model answer: Hi Lan, let's watch a film on Saturday.\",\"checklist\":" + checklist + "}]}";
    }

    private static final String GOOD_CHECKLIST = "[{\"code\":\"INVITE\",\"criterion\":\"Có lời mời.\",\"knowledgePointCode\":\"W40_SHORT_MESSAGE\"},"
            + "{\"code\":\"INVITE\",\"criterion\":\"Câu đúng trật tự.\",\"knowledgePointCode\":\"G55_PATTERNS\",\"required\":true}]";

    @Test
    void aPromptRewordedFromAnotherOneOrFromAnotherPointOfTheLessonIsDropped() throws Exception {
        bank.put(grammar.getId(), List.of("Task: Write an email asking your teacher for more time."));
        String items = String.join(",", item("Task: Write a message inviting a friend to a film."),
                item("Task: Write a message inviting your friend to a film."),
                item("Task: Write an email asking your teacher for some more time."));

        JsonNode result = json.readTree(generate("{\"items\":[" + items + "]}", new AtomicReference<>(), 3).resultJson());

        assertThat(result.path("items")).hasSize(1);
        assertThat(result.path("rejected")).extracting(entry -> entry.path("reason").asText())
                .containsExactly("DUPLICATE_STEM", "DUPLICATE_STEM");
    }

    @Test
    void anEditThatRepeatsAnotherPromptIsRefused() throws Exception {
        UUID first = UUID.randomUUID();
        UUID second = UUID.randomUUID();
        AiDraft draft = readyDraft(request(null, 2), List.of(first, second));
        bank.put(grammar.getId(), List.of("Task: Describe the park near your house."));
        EditDraftItemUseCase editor = editor();

        for (String repeated : List.of("Task: prompt number one about the films",
                "Task: Describe the park near your home house.")) {
            assertThatThrownBy(() -> editor.edit(author, draft.getId(), second, 0, new QuestionDraftItemPatch(repeated,
                    null, null, null, null, null, null, null, null, null, null, null)))
                    .isInstanceOfSatisfying(InvalidDraftItemException.class,
                            refused -> assertThat(refused.getReason()).isEqualTo("DUPLICATE_STEM"));
        }
    }

    @Test
    void aPromptTheBankGainedSinceItWasWrittenIsNotApproved() throws Exception {
        knowPoints();
        UUID itemId = UUID.randomUUID();
        AiDraft draft = readyDraft(request(null, 1), List.of(itemId));
        bank.put(grammar.getId(), List.of("Task: prompt number one about the films"));
        Lesson lesson = new Lesson(lessonId, UUID.randomUUID(), "L-1", "Lesson", null, null, 10, 0, LessonStatus.DRAFT,
                Instant.now(), new ArrayList<>(), List.of(message.getId(), grammar.getId()));
        LessonAuthoringRepository lessons = mock(LessonAuthoringRepository.class);
        when(lessons.lockAndFindById(lessonId)).thenReturn(Optional.of(lesson));
        when(lessons.courseTopicSkillForLesson(lessonId)).thenReturn(Optional.of(Skill.WRITING));
        CreateQuestionUseCase create = mock(CreateQuestionUseCase.class);
        var approval = new ApproveQuestionDraftUseCase(drafts, create, mock(AddQuestionVersionUseCase.class), json,
                Clock.fixed(Instant.now(), ZoneOffset.UTC), lessons, mock(QuestionRepository.class), stems, points);

        assertThatThrownBy(() -> approval.execute(author, draft.getId(), List.of(itemId), 0))
                .isInstanceOfSatisfying(InvalidDraftItemException.class,
                        refused -> assertThat(refused.getReason()).isEqualTo("DUPLICATE_STEM"));
        org.mockito.Mockito.verifyNoInteractions(create);
    }

    private static String item(String stem) {
        String reply = reply(stem, GOOD_CHECKLIST);
        return reply.substring(reply.indexOf('[') + 1, reply.lastIndexOf("]}"));
    }

    private AiDraft draft(DraftStatus status, QuestionDraftRequest request, String result) throws Exception {
        return new AiDraft(UUID.randomUUID(), DraftKind.QUESTIONS, status, author, json.writeValueAsString(request),
                result, null, "m", "SHORT_WRITING-v1", Instant.now(), Instant.now(), Instant.now(), null, null, null);
    }

    private GenerationOutcome generate(String reply, AtomicReference<String> prompt) throws Exception {
        return generate(reply, prompt, 1);
    }

    private GenerationOutcome generate(String reply, AtomicReference<String> prompt, int count) throws Exception {
        knowPoints();
        var generator = new QuestionDraftGenerator(text -> {
            prompt.set(text);
            return new GenerationReply(reply, "m-1");
        }, points, mock(KnowledgePrerequisiteRepository.class), mock(ErrorTypeRepository.class), stems, json,
                new ContentAiProperties(), new SectionQuestionRules(80, 20_000, 10, .8, .5, 3, 12, 400, 20));
        return generator.generate(draft(DraftStatus.GENERATING, request(null, count), null));
    }

    @Test
    void aGeneratedItemHasEveryFieldOfTheManualFormAndTheAuthorsWordRange() throws Exception {
        AtomicReference<String> prompt = new AtomicReference<>();
        String reply = reply("Task: Write a message inviting a friend to a film.", GOOD_CHECKLIST)
                .replace("\"hint\"", "\"format\":\"OUTLINE\",\"minWords\":500,\"chartFacts\":\"Tickets cost 5 dollars.\",\"hint\"");

        GenerationOutcome outcome = generate(reply, prompt);

        JsonNode item = json.readTree(outcome.resultJson()).path("items").get(0);
        assertThat(item.path("stem").asText()).startsWith("Task:");
        assertThat(item.path("hint").asText()).isEqualTo("Nói rõ thời gian.");
        assertThat(item.path("explanation").asText()).startsWith("Model answer:");
        assertThat(item.path("options")).isEmpty();
        JsonNode spec = item.path("answerSpec");
        assertThat(spec.path("type").asText()).isEqualTo("ESSAY");
        assertThat(spec.path("task").asText()).isEqualTo("SHORT");
        assertThat(spec.path("format").asText()).isEqualTo("PARAGRAPH");
        assertThat(spec.path("minWords").asInt()).isEqualTo(25);
        assertThat(spec.path("maxWords").asInt()).isEqualTo(60);
        assertThat(spec.path("chartFacts").asText()).isEqualTo("Tickets cost 5 dollars.");
        assertThat(spec.path("checklist")).extracting(entry -> entry.path("code").asText()).doesNotHaveDuplicates();
        assertThat(outcome.promptVersion()).isEqualTo("SHORT_WRITING-v1");
        assertThat(prompt.get()).contains("25 đến 60 từ", "- G55_PATTERNS", "- W40_SHORT_MESSAGE", "An old prompt");
    }

    @Test
    void aChecklistThatDoesNotProveTheRequestedPointIsRejected() {
        String onlyGrammar = "[{\"code\":\"A\",\"criterion\":\"a\",\"knowledgePointCode\":\"G55_PATTERNS\"},"
                + "{\"code\":\"B\",\"criterion\":\"b\",\"knowledgePointCode\":\"G55_PATTERNS\"}]";
        assertThatThrownBy(() -> generate(reply("Task: Say hello.", onlyGrammar), new AtomicReference<>()))
                .hasMessageContaining("không có câu hỏi dùng được");
    }

    private EditDraftItemUseCase editor() {
        when(drafts.save(any(AiDraft.class))).thenAnswer(call -> call.getArgument(0));
        return new EditDraftItemUseCase(drafts, mock(ErrorTypeRepository.class), stems, json,
                new SectionQuestionRules(80, 20_000, 10, .8, .5, 3, 12, 400, 20));
    }

    private AiDraft readyDraft(QuestionDraftRequest request, List<UUID> itemIds) throws Exception {
        StringBuilder items = new StringBuilder();
        for (int index = 0; index < itemIds.size(); index++) {
            if (index > 0) items.append(',');
            items.append("{\"itemId\":\"").append(itemIds.get(index)).append("\",\"stem\":\"Task: prompt number ")
                    .append(index == 0 ? "one about films" : "two concerning a holiday plan").append("\",\"hint\":\"Gợi ý\",")
                    .append("\"explanation\":\"Model answer: ok\",\"difficulty\":\"MEDIUM\",\"options\":[],")
                    .append("\"answerSpec\":{\"type\":\"ESSAY\",\"task\":\"SHORT\",\"format\":\"PARAGRAPH\",\"minWords\":25,\"maxWords\":60,")
                    .append("\"checklist\":").append(GOOD_CHECKLIST.replaceFirst("INVITE", "FIRST")).append("}}");
        }
        AiDraft draft = draft(DraftStatus.READY, request, "{\"revision\":0,\"items\":[" + items + "],\"rejected\":[]}");
        when(drafts.findById(draft.getId())).thenReturn(Optional.of(draft));
        when(drafts.findByIdForUpdate(draft.getId())).thenReturn(Optional.of(draft));
        return draft;
    }

    @Test
    void anAuthorEditsEveryFieldOfAWritingItem() throws Exception {
        UUID itemId = UUID.randomUUID();
        AiDraft draft = readyDraft(request(null, 1), List.of(itemId));

        AiDraft saved = editor().edit(author, draft.getId(), itemId, 0, new QuestionDraftItemPatch("Task: New prompt.",
                "Model answer: new", null, null, null, null, "", "REWRITE", 30, 70, "Facts", List.of(
                new QuestionDraftItemPatch.ChecklistItem("", "W40_SHORT_MESSAGE", "Mới", false),
                new QuestionDraftItemPatch.ChecklistItem("KEEP", "W40_SHORT_MESSAGE", "Giữ", null))));

        JsonNode item = json.readTree(saved.getResultJson()).path("items").get(0);
        assertThat(item.has("hint")).isFalse();
        JsonNode spec = item.path("answerSpec");
        assertThat(spec.path("format").asText()).isEqualTo("REWRITE");
        assertThat(spec.path("minWords").asInt()).isEqualTo(30);
        assertThat(spec.path("maxWords").asInt()).isEqualTo(70);
        assertThat(spec.path("chartFacts").asText()).isEqualTo("Facts");
        assertThat(spec.path("checklist").get(0).path("code").asText()).isEqualTo("C1");
        assertThat(spec.path("checklist").get(0).path("required").asBoolean()).isFalse();
        assertThat(spec.path("checklist").get(1).has("required")).isFalse();
    }

    @Test
    void anEditThatBreaksTheRulesIsRefused() throws Exception {
        UUID itemId = UUID.randomUUID();
        AiDraft draft = readyDraft(request(null, 1), List.of(itemId));
        EditDraftItemUseCase editor = editor();

        assertThatThrownBy(() -> editor.edit(author, draft.getId(), itemId, 0, new QuestionDraftItemPatch(null, null,
                null, null, null, null, null, null, 80, 20, null, null)))
                .isInstanceOfSatisfying(InvalidDraftItemException.class,
                        refused -> assertThat(refused.getReason()).isEqualTo("BAD_WORD_RANGE"));
        assertThatThrownBy(() -> editor.edit(author, draft.getId(), itemId, 0, new QuestionDraftItemPatch(null, null,
                null, null, null, null, null, null, null, null, null, List.of(
                new QuestionDraftItemPatch.ChecklistItem("A", "OTHER_LESSON_POINT", "x", null)))))
                .isInstanceOfSatisfying(InvalidDraftItemException.class,
                        refused -> assertThat(refused.getReason()).isEqualTo("BAD_CHECKLIST"));
    }

    @Test
    void eachApprovedPromptGetsItsOwnBlockWithThePointsOfItsChecklist() throws Exception {
        knowPoints();
        UUID first = UUID.randomUUID();
        UUID second = UUID.randomUUID();
        UUID openedFrom = UUID.randomUUID();
        UUID heldQuestion = UUID.randomUUID();
        AiDraft draft = readyDraft(request(openedFrom, 2), List.of(first, second));
        Lesson lesson = new Lesson(lessonId, UUID.randomUUID(), "L-1", "Lesson", null, null, 10, 0, LessonStatus.DRAFT,
                Instant.now(), new ArrayList<>(List.of(new LessonBlock(openedFrom, lessonId, BlockType.EXERCISE, 0, null,
                null, List.of(), List.of(heldQuestion), List.of()))), List.of(message.getId(), grammar.getId()));
        LessonAuthoringRepository lessons = mock(LessonAuthoringRepository.class);
        when(lessons.lockAndFindById(lessonId)).thenReturn(Optional.of(lesson));
        when(lessons.courseTopicSkillForLesson(lessonId)).thenReturn(Optional.of(Skill.WRITING));
        CreateQuestionUseCase create = mock(CreateQuestionUseCase.class);
        QuestionRepository questions = mock(QuestionRepository.class);
        List<UUID> versionIds = List.of(UUID.randomUUID(), UUID.randomUUID());
        List<QuestionResult> created = new ArrayList<>();
        for (UUID versionId : versionIds) {
            UUID questionId = UUID.randomUUID();
            created.add(new QuestionResult(questionId, QuestionType.ESSAY, Skill.WRITING, null, null, null, Instant.now(), Instant.now()));
            Question question = mock(Question.class);
            QuestionVersion version = mock(QuestionVersion.class);
            when(version.getId()).thenReturn(versionId);
            when(question.getVersions()).thenReturn(new ArrayList<>(List.of(version)));
            when(questions.findById(questionId)).thenReturn(Optional.of(question));
        }
        when(create.execute(any(CreateQuestionCommand.class))).thenReturn(created.get(0), created.get(1));
        AddQuestionVersionUseCase addVersion = mock(AddQuestionVersionUseCase.class);
        when(drafts.save(draft)).thenReturn(draft);

        new ApproveQuestionDraftUseCase(drafts, create, addVersion, json, Clock.fixed(Instant.now(), ZoneOffset.UTC),
                lessons, questions, stems, points).execute(author, draft.getId(), List.of(first, second), 0);

        // The block the request was opened from keeps its question; the prompts do not join it.
        assertThat(lesson.getBlocks()).hasSize(3)
                .extracting(LessonBlock::getQuestionVersionIds)
                .containsExactly(List.of(heldQuestion), List.of(versionIds.get(0)), List.of(versionIds.get(1)));
        ArgumentCaptor<AddQuestionVersionCommand> command = ArgumentCaptor.forClass(AddQuestionVersionCommand.class);
        verify(addVersion, times(2)).execute(command.capture());
        AddQuestionVersionCommand version = command.getAllValues().get(0);
        assertThat(version.hint()).isEqualTo("Gợi ý");
        assertThat(version.options()).isEmpty();
        assertThat(version.answerSpecJson()).contains("\"checklist\"", "\"maxWords\":60");
        assertThat(version.knowledgePoints()).extracting(AddQuestionVersionCommand.KnowledgePointInput::knowledgePointId)
                .containsExactlyInAnyOrder(message.getId(), grammar.getId());
    }

    private RequestQuestionDraftUseCase requester(StartAiDraftUseCase start) {
        knowPoints();
        Lesson lesson = new Lesson(lessonId, UUID.randomUUID(), "L-1", "Lesson", null, null, 10, 0, LessonStatus.DRAFT,
                Instant.now(), List.of(), List.of(message.getId(), grammar.getId()));
        LessonAuthoringRepository lessons = mock(LessonAuthoringRepository.class);
        when(lessons.lockAndFindById(lessonId)).thenReturn(Optional.of(lesson));
        when(lessons.courseTopicSkillForLesson(lessonId)).thenReturn(Optional.of(Skill.WRITING));
        QuestionDraftLimits limits = mock(QuestionDraftLimits.class);
        when(limits.maxItemsPerRequest()).thenReturn(10);
        return new RequestQuestionDraftUseCase(points, start, json, limits, lessons, drafts,
                mock(LessonSourceStore.class), new LessonSourceRules(30, 80, 3, 10, 20_000));
    }

    private QuestionDraftRequest asked(UUID pointId, int count, QuestionDraftRequest.ShortWriting chosen) {
        return new QuestionDraftRequest(pointId, QuestionType.ESSAY, count, null, null, lessonId, null, null, null,
                chosen, null);
    }

    @Test
    void theRequestStoresTheLessonPointsAndSkill() throws Exception {
        StartAiDraftUseCase start = mock(StartAiDraftUseCase.class);

        requester(start).execute(author, asked(message.getId(), 2,
                new QuestionDraftRequest.ShortWriting("CORRECT", 25, 60, null)));

        ArgumentCaptor<String> body = ArgumentCaptor.forClass(String.class);
        verify(start).execute(any(), any(), body.capture(), org.mockito.ArgumentMatchers.anyInt());
        QuestionDraftRequest stored = json.readValue(body.getValue(), QuestionDraftRequest.class);
        assertThat(stored.lessonSkill()).isEqualTo(Skill.WRITING);
        assertThat(stored.shortWriting().points()).extracting(QuestionDraftRequest.ShortWriting.Point::code)
                .containsExactly("G55_PATTERNS", "W40_SHORT_MESSAGE");
    }

    @Test
    void theRequestRefusesGrammarPointsTooManyPromptsAndABadRange() {
        RequestQuestionDraftUseCase requester = requester(mock(StartAiDraftUseCase.class));
        var chosen = new QuestionDraftRequest.ShortWriting("PARAGRAPH", 25, 60, null);

        assertThatThrownBy(() -> requester.execute(author, asked(grammar.getId(), 1, chosen)))
                .hasMessageContaining("kỹ năng Viết");
        assertThatThrownBy(() -> requester.execute(author, asked(message.getId(), 4, chosen)))
                .hasMessageContaining("từ 1 đến 3");
        assertThatThrownBy(() -> requester.execute(author, asked(message.getId(), 1,
                new QuestionDraftRequest.ShortWriting("PARAGRAPH", 70, 60, null)))).hasMessageContaining("Số từ");
        assertThatThrownBy(() -> requester.execute(author, asked(message.getId(), 1,
                new QuestionDraftRequest.ShortWriting("ESSAY", 25, 60, null)))).hasMessageContaining("dạng bài");
    }

    @Test
    void grammarInAWritingLessonIsAskedForSentenceBuilding() throws Exception {
        knowPoints();
        AtomicReference<String> prompt = new AtomicReference<>();
        ErrorTypeRepository errorTypes = mock(ErrorTypeRepository.class);
        var generator = new QuestionDraftGenerator(text -> {
            prompt.set(text);
            return new GenerationReply("{\"items\":[{\"stem\":\"Q\",\"explanation\":\"E\",\"accepted\":[\"a\"]}]}", "m");
        }, points, mock(KnowledgePrerequisiteRepository.class), errorTypes, stems, json, new ContentAiProperties(),
                new SectionQuestionRules(80, 20_000, 10, .8, .5, 3, 12, 400, 20));
        for (Skill lessonSkill : new Skill[]{Skill.WRITING, Skill.READING}) {
            generator.generate(draft(DraftStatus.GENERATING, new QuestionDraftRequest(grammar.getId(),
                    QuestionType.FILL_IN_BLANK, 1, QuestionDifficulty.MEDIUM, null, lessonId, null, null, null, null,
                    lessonSkill), null));
            assertThat(prompt.get().contains("bài luyện Viết")).isEqualTo(lessonSkill == Skill.WRITING);
        }
    }
}
