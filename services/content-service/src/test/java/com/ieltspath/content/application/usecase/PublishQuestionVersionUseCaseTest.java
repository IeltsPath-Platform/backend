package com.ieltspath.content.application.usecase;

import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.never;
import static org.mockito.ArgumentMatchers.any;
import java.util.UUID;
import com.ieltspath.content.domain.exception.QuestionVersionNotFoundException;
import com.ieltspath.content.domain.exception.QuestionNotFoundException;
import com.ieltspath.content.domain.exception.QuestionDifficultyRequiredForPublicationException;
import com.ieltspath.content.domain.exception.QuestionVersionStateException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.ieltspath.content.domain.aggregate.KnowledgePoint;
import com.ieltspath.content.domain.aggregate.Question;
import com.ieltspath.content.domain.entity.QuestionKnowledgePoint;
import com.ieltspath.content.domain.entity.QuestionVersion;
import com.ieltspath.content.domain.repository.KnowledgePointRepository;
import com.ieltspath.content.domain.exception.QuestionVersionNotPublishableException;
import com.ieltspath.content.domain.repository.QuestionRepository;
import com.ieltspath.content.domain.vo.*;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class PublishQuestionVersionUseCaseTest {
    private final QuestionRepository questions = mock(QuestionRepository.class);
    private final PublishQuestionVersionUseCase useCase = new PublishQuestionVersionUseCase(questions, new ObjectMapper());

    @Test
    void publishesValidDraftVersionAndSelectsItOnQuestion() {
        Question question = Question.create(QuestionType.MULTIPLE_CHOICE, Skill.READING, null);
        QuestionVersion version = QuestionVersion.create(question.getId(), 1, "Stem",
                List.of(new QuestionOptionPayload("A", "One", 1)),
                "{\"type\":\"CHOICE\",\"correct\":\"A\"}", null, QuestionDifficulty.MEDIUM);
        question.addVersion(version);
        when(questions.findByIdForUpdate(question.getId())).thenReturn(Optional.of(question));
        when(questions.save(question)).thenReturn(question);

        var result = useCase.execute(question.getId(), version.getId());

        assertThat(result.currentPublishedVersionId()).isEqualTo(version.getId());
        assertThat(question.getVersions().get(0).getStatus()).isEqualTo(PublicationStatus.PUBLISHED);
    }

    @Test
    void rejectsInvalidDraftAnswerSpecification() {
        Question question = Question.create(QuestionType.MULTIPLE_CHOICE, Skill.READING, null);
        QuestionVersion version = QuestionVersion.create(question.getId(), 1, "Stem", List.of(),
                "{\"type\":\"CHOICE\",\"correct\":\"Z\"}", null, QuestionDifficulty.MEDIUM);
        question.addVersion(version);
        when(questions.findByIdForUpdate(question.getId())).thenReturn(Optional.of(question));

        assertThatThrownBy(() -> useCase.execute(question.getId(), version.getId()))
                .isInstanceOf(QuestionVersionNotPublishableException.class);
        assertThat(question.getCurrentPublishedVersionId()).isNull();
    }

    private Question questionWith(QuestionType type, String spec, List<QuestionOptionPayload> options,
                                  QuestionDifficulty difficulty) {
        Question question = Question.create(type, type == QuestionType.ESSAY ? Skill.WRITING : Skill.READING, null);
        question.addVersion(QuestionVersion.create(question.getId(), 1, "Stem", options, spec, null, difficulty));
        when(questions.findByIdForUpdate(question.getId())).thenReturn(Optional.of(question));
        return question;
    }

    private static final List<QuestionOptionPayload> AB = List.of(
            new QuestionOptionPayload("A", "One", 1), new QuestionOptionPayload("B", "Two", 2));

    private boolean publishes(Question question) {
        try {
            useCase.execute(question.getId(), question.getVersions().getFirst().getId());
            return true;
        } catch (QuestionVersionNotPublishableException refused) {
            return false;
        }
    }

    @Test
    void aChoiceWithTwoOptionsAndAValidKeyIsPublished() {
        Question question = questionWith(QuestionType.MULTIPLE_CHOICE, "{\"type\":\"CHOICE\",\"correct\":\"B\"}", AB,
                QuestionDifficulty.MEDIUM);
        when(questions.save(question)).thenReturn(question);
        assertThat(publishes(question)).isTrue();
        assertThat(question.getCurrentPublishedVersionId()).isEqualTo(question.getVersions().getFirst().getId());
    }

    @Test
    void onlyADraftVersionCanBePublished() {
        Question question = questionWith(QuestionType.MULTIPLE_CHOICE, "{\"type\":\"CHOICE\",\"correct\":\"A\"}", AB,
                QuestionDifficulty.MEDIUM);
        UUID versionId = question.getVersions().getFirst().getId();
        question.publishVersion(versionId);
        assertThatThrownBy(() -> useCase.execute(question.getId(), versionId))
                .isInstanceOf(QuestionVersionStateException.class)
                .hasMessage("Chỉ xuất bản được phiên bản câu hỏi nháp");
        question.archiveVersion(versionId);
        assertThatThrownBy(() -> useCase.execute(question.getId(), versionId))
                .isInstanceOf(QuestionVersionStateException.class);
        verify(questions, never()).save(any());
    }

    @Test
    void aVersionWithoutDifficultyCannotBePublished() {
        Question question = questionWith(QuestionType.MULTIPLE_CHOICE, "{\"type\":\"CHOICE\",\"correct\":\"A\"}", AB, null);
        assertThatThrownBy(() -> useCase.execute(question.getId(), question.getVersions().getFirst().getId()))
                .isInstanceOf(QuestionDifficultyRequiredForPublicationException.class);
        verify(questions, never()).save(any());
    }

    @Test
    void unknownQuestionsAndVersionsAreNotFound() {
        UUID missing = UUID.randomUUID();
        when(questions.findByIdForUpdate(missing)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> useCase.execute(missing, UUID.randomUUID())).isInstanceOf(QuestionNotFoundException.class);
        Question question = questionWith(QuestionType.MULTIPLE_CHOICE, "{\"type\":\"CHOICE\",\"correct\":\"A\"}", AB,
                QuestionDifficulty.MEDIUM);
        assertThatThrownBy(() -> useCase.execute(question.getId(), UUID.randomUUID()))
                .isInstanceOf(QuestionVersionNotFoundException.class);
    }

    @Test
    void everyMalformedChoiceSpecIsRefused() {
        for (String spec : List.of("not json", "[]", "{\"type\":\"CHOICE\",\"correct\":\" \"}",
                "{\"type\":\"CHOICE\",\"correct\":1}", "{\"type\":\"MATCH\",\"correct\":\"A\"}")) {
            assertThat(publishes(questionWith(QuestionType.MULTIPLE_CHOICE, spec, AB, QuestionDifficulty.MEDIUM)))
                    .as(spec).isFalse();
        }
        verify(questions, never()).save(any());
    }

    @Test
    void everyMalformedFillSpecIsRefused() {
        for (String spec : List.of("{\"type\":\"FILL\",\"accepted\":[]}", "{\"type\":\"FILL\",\"accepted\":[\"x\",\" \"]}",
                "{\"type\":\"FILL\",\"accepted\":[\"x\",2]}")) {
            assertThat(publishes(questionWith(QuestionType.FILL_IN_BLANK, spec, List.of(), QuestionDifficulty.MEDIUM)))
                    .as(spec).isFalse();
        }
    }

    @Test
    void anEssayPassBandRunsFromFourToNineInHalfBands() {
        for (String band : List.of("4.0", "9.0")) {
            Question question = questionWith(QuestionType.ESSAY,
                    "{\"type\":\"ESSAY\",\"task\":\"TASK_2\",\"passBand\":" + band + "}", List.of(), QuestionDifficulty.MEDIUM);
            when(questions.save(question)).thenReturn(question);
            assertThat(publishes(question)).as(band).isTrue();
        }
        for (String band : List.of("3.5", "9.5", "6.25", "\"6.0\"")) {
            assertThat(publishes(questionWith(QuestionType.ESSAY,
                    "{\"type\":\"ESSAY\",\"task\":\"TASK_2\",\"passBand\":" + band + "}", List.of(), QuestionDifficulty.MEDIUM)))
                    .as(band).isFalse();
        }
    }

    @Test
    void taskOneChartFactsHaveOneToTwoThousandCharacters() {
        for (int length : new int[]{1, 2000}) {
            Question question = questionWith(QuestionType.ESSAY, "{\"type\":\"ESSAY\",\"task\":\"TASK_1\",\"passBand\":6.0,"
                    + "\"chartFacts\":\"" + "f".repeat(length) + "\"}", List.of(), QuestionDifficulty.MEDIUM);
            when(questions.save(question)).thenReturn(question);
            assertThat(publishes(question)).as("%d characters", length).isTrue();
        }
        for (int length : new int[]{0, 2001}) {
            assertThat(publishes(questionWith(QuestionType.ESSAY, "{\"type\":\"ESSAY\",\"task\":\"TASK_1\",\"passBand\":6.0,"
                    + "\"chartFacts\":\"" + "f".repeat(length) + "\"}", List.of(), QuestionDifficulty.MEDIUM)))
                    .as("%d characters", length).isFalse();
        }
    }

    private static final UUID KP_OVERVIEW = UUID.randomUUID();
    private static final UUID KP_DATA = UUID.randomUUID();
    private final KnowledgePointRepository knowledgePoints = mock(KnowledgePointRepository.class);
    private final PublishQuestionVersionUseCase shortUseCase =
            new PublishQuestionVersionUseCase(questions, new ObjectMapper(), knowledgePoints);

    private static KnowledgePoint knowledgePoint(UUID id, String code) {
        KnowledgePoint point = mock(KnowledgePoint.class);
        when(point.getId()).thenReturn(id);
        when(point.getCode()).thenReturn(code);
        return point;
    }

    private static String shortSpec(String format, String words, String checklist) {
        return "{\"type\":\"ESSAY\",\"task\":\"SHORT\",\"format\":\"" + format + "\"," + words
                + ",\"checklist\":" + checklist + "}";
    }

    private static final String WORDS = "\"minWords\":20,\"maxWords\":80";
    private static final String ONE_ITEM = "[{\"code\":\"OV\",\"knowledgePointCode\":\"W_OVERVIEW\",\"criterion\":\"Overview\"}]";

    /** A short writing question mapped to the overview and data knowledge points. */
    private Question shortQuestion(String spec) {
        Question question = questionWith(QuestionType.ESSAY, spec, List.of(), QuestionDifficulty.MEDIUM);
        QuestionVersion version = question.getVersions().getFirst();
        version.addKnowledgePoint(new QuestionKnowledgePoint(version.getId(), KP_OVERVIEW, java.math.BigDecimal.ONE));
        version.addKnowledgePoint(new QuestionKnowledgePoint(version.getId(), KP_DATA, java.math.BigDecimal.ONE));
        // Built before the stubbing starts: stubbing another mock inside thenReturn(...) is an unfinished stubbing.
        List<KnowledgePoint> points = List.of(knowledgePoint(KP_OVERVIEW, "W_OVERVIEW"), knowledgePoint(KP_DATA, "W_DATA"));
        when(knowledgePoints.findByIds(any())).thenReturn(points);
        return question;
    }

    private boolean publishesShort(String spec) {
        Question question = shortQuestion(spec);
        when(questions.save(question)).thenReturn(question);
        try {
            shortUseCase.execute(question.getId(), question.getVersions().getFirst().getId());
            return true;
        } catch (QuestionVersionNotPublishableException refused) {
            return false;
        }
    }

    @Test
    void aCompleteShortWritingPromptIsPublishedWithoutAPassBand() {
        assertThat(publishesShort(shortSpec("PARAGRAPH", WORDS, ONE_ITEM))).isTrue();
        assertThat(publishesShort(shortSpec("COMPLETE", "\"minWords\":1,\"maxWords\":1", ONE_ITEM))).isTrue();
        String twoItems = "[{\"code\":\"OV\",\"knowledgePointCode\":\"W_OVERVIEW\",\"criterion\":\"Overview\"},"
                + "{\"code\":\"DT\",\"knowledgePointCode\":\"W_DATA\",\"criterion\":\"Data\"},"
                + "{\"code\":\"DT2\",\"knowledgePointCode\":\"W_DATA\",\"criterion\":\"More data\"}]";
        assertThat(publishesShort(shortSpec("REWRITE", WORDS, twoItems))).isTrue();
    }

    @Test
    void everyIncompleteShortWritingPromptIsRefused() {
        String duplicateCodes = "[{\"code\":\"OV\",\"knowledgePointCode\":\"W_OVERVIEW\",\"criterion\":\"A\"},"
                + "{\"code\":\"OV\",\"knowledgePointCode\":\"W_DATA\",\"criterion\":\"B\"}]";
        String foreignKnowledgePoint = "[{\"code\":\"OV\",\"knowledgePointCode\":\"W_OTHER\",\"criterion\":\"A\"}]";
        String noCriterion = "[{\"code\":\"OV\",\"knowledgePointCode\":\"W_OVERVIEW\",\"criterion\":\" \"}]";
        String noKnowledgePoint = "[{\"code\":\"OV\",\"criterion\":\"A\"}]";
        for (String spec : List.of(
                shortSpec("PARAGRAPH", WORDS, "[]"),
                shortSpec("PARAGRAPH", WORDS, "{}"),
                shortSpec("PARAGRAPH", WORDS, duplicateCodes),
                shortSpec("PARAGRAPH", WORDS, foreignKnowledgePoint),
                shortSpec("PARAGRAPH", WORDS, noCriterion),
                shortSpec("PARAGRAPH", WORDS, noKnowledgePoint),
                shortSpec("LETTER", WORDS, ONE_ITEM),
                shortSpec("PARAGRAPH", "\"minWords\":0,\"maxWords\":80", ONE_ITEM),
                shortSpec("PARAGRAPH", "\"minWords\":81,\"maxWords\":80", ONE_ITEM),
                shortSpec("PARAGRAPH", "\"minWords\":20.5,\"maxWords\":80", ONE_ITEM),
                shortSpec("PARAGRAPH", "\"minWords\":20", ONE_ITEM),
                shortSpec("PARAGRAPH", "\"minWords\":\"20\",\"maxWords\":80", ONE_ITEM))) {
            assertThat(publishesShort(spec)).as(spec).isFalse();
        }
    }

    private String refusalCode(String spec) {
        Question question = shortQuestion(spec);
        try {
            shortUseCase.execute(question.getId(), question.getVersions().getFirst().getId());
        } catch (com.ieltspath.content.domain.exception.ShortWritingInvalidException refused) {
            assertThat(refused.getMessage()).isNotBlank().isNotEqualTo(refused.getCode());
            return refused.getCode();
        }
        return "PUBLISHED";
    }

    @Test
    void aRefusedShortWritingPromptSaysWhetherTheSpecOrTheChecklistIsWrong() {
        String foreignKnowledgePoint = "[{\"code\":\"OV\",\"knowledgePointCode\":\"W_OTHER\",\"criterion\":\"A\"}]";
        assertThat(refusalCode(shortSpec("PARAGRAPH", WORDS, "[]"))).isEqualTo("ESSAY_CHECKLIST_INVALID");
        assertThat(refusalCode(shortSpec("PARAGRAPH", WORDS, foreignKnowledgePoint))).isEqualTo("ESSAY_CHECKLIST_INVALID");
        assertThat(refusalCode(shortSpec("LETTER", WORDS, ONE_ITEM))).isEqualTo("ESSAY_SHORT_INVALID");
        assertThat(refusalCode(shortSpec("PARAGRAPH", "\"minWords\":81,\"maxWords\":80", ONE_ITEM)))
                .isEqualTo("ESSAY_SHORT_INVALID");
    }

    @Test
    void aShortWritingChecklistNamesAtMostFourKnowledgePoints() {
        List<UUID> ids = List.of(UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(),
                UUID.randomUUID());
        Question question = questionWith(QuestionType.ESSAY, shortSpec("PARAGRAPH", WORDS, checklistOver(5)), List.of(),
                QuestionDifficulty.MEDIUM);
        QuestionVersion version = question.getVersions().getFirst();
        ids.forEach(id -> version.addKnowledgePoint(new QuestionKnowledgePoint(version.getId(), id,
                java.math.BigDecimal.ONE)));
        List<KnowledgePoint> points = new java.util.ArrayList<>();
        for (int i = 0; i < ids.size(); i++) points.add(knowledgePoint(ids.get(i), "KP_" + i));
        when(knowledgePoints.findByIds(any())).thenReturn(points);

        assertThatThrownBy(() -> shortUseCase.execute(question.getId(), version.getId()))
                .isInstanceOf(QuestionVersionNotPublishableException.class);

        Question four = questionWith(QuestionType.ESSAY, shortSpec("PARAGRAPH", WORDS, checklistOver(4)), List.of(),
                QuestionDifficulty.MEDIUM);
        QuestionVersion fourVersion = four.getVersions().getFirst();
        ids.forEach(id -> fourVersion.addKnowledgePoint(new QuestionKnowledgePoint(fourVersion.getId(), id,
                java.math.BigDecimal.ONE)));
        when(questions.save(four)).thenReturn(four);
        shortUseCase.execute(four.getId(), fourVersion.getId());
        assertThat(four.getCurrentPublishedVersionId()).isEqualTo(fourVersion.getId());
    }

    private static String checklistOver(int knowledgePointCount) {
        StringBuilder items = new StringBuilder("[");
        for (int i = 0; i < knowledgePointCount; i++) {
            if (i > 0) items.append(',');
            items.append("{\"code\":\"I").append(i).append("\",\"knowledgePointCode\":\"KP_").append(i)
                    .append("\",\"criterion\":\"Criterion ").append(i).append("\"}");
        }
        return items.append(']').toString();
    }

    @Test
    void aShortWritingPromptWithoutMappedKnowledgePointsIsRefused() {
        Question question = questionWith(QuestionType.ESSAY, shortSpec("PARAGRAPH", WORDS, ONE_ITEM), List.of(),
                QuestionDifficulty.MEDIUM);

        assertThatThrownBy(() -> shortUseCase.execute(question.getId(), question.getVersions().getFirst().getId()))
                .isInstanceOf(QuestionVersionNotPublishableException.class);
        verify(questions, never()).save(any());
    }

    @Test
    void aShortWritingPromptIsRefusedWhenNoKnowledgePointRepositoryIsAvailable() {
        Question question = questionWith(QuestionType.ESSAY, shortSpec("PARAGRAPH", WORDS, ONE_ITEM), List.of(),
                QuestionDifficulty.MEDIUM);
        QuestionVersion version = question.getVersions().getFirst();
        version.addKnowledgePoint(new QuestionKnowledgePoint(version.getId(), KP_OVERVIEW, java.math.BigDecimal.ONE));

        assertThat(publishes(question)).isFalse();
    }

    @Test
    void anEssaySpecMustMatchTheQuestionType() {
        assertThat(publishes(questionWith(QuestionType.ESSAY, "{\"type\":\"CHOICE\",\"correct\":\"A\"}", AB,
                QuestionDifficulty.MEDIUM))).isFalse();
        assertThat(publishes(questionWith(QuestionType.MULTIPLE_CHOICE, "{\"type\":\"ESSAY\",\"task\":\"TASK_2\",\"passBand\":6.0}",
                AB, QuestionDifficulty.MEDIUM))).isFalse();
        assertThat(publishes(questionWith(QuestionType.ESSAY, "{\"type\":\"ESSAY\",\"task\":\"TASK_3\",\"passBand\":6.0}",
                List.of(), QuestionDifficulty.MEDIUM))).isFalse();
    }
}
