package com.ieltspath.content.application.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.ieltspath.content.application.port.ContentGenerationException;
import com.ieltspath.content.application.result.SectionQuestionRules;
import com.ieltspath.content.domain.vo.QuestionType;
import com.ieltspath.content.domain.vo.Skill;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class SourceQuestionWriterTest {
    private static final String SOURCE = "The cooking course starts in June, and runs for six weeks. "
            + "Lessons cost 24 pounds and every student receives a recipe book on the first evening.";

    private final ObjectMapper json = new ObjectMapper();
    private final SourceQuestionWriter writer = new SourceQuestionWriter(json,
            new SectionQuestionRules(80, 20_000, 10, .8, .5, 3, 12, 400, 20));

    private SourceQuestionWriter.Written write(String items, QuestionType type, Skill skill, int count) {
        return writer.write("{\"items\":[" + items + "]}",
                new SourceQuestionWriter.Context(type, skill, SOURCE, List.of(), count));
    }

    private static String choice(String stem, String evidence, int options, String correct) {
        StringBuilder list = new StringBuilder();
        for (int i = 0; i < options; i++) {
            list.append(i == 0 ? "" : ",").append("{\"optionKey\":\"").append((char) ('A' + i))
                    .append("\",\"content\":\"option ").append(stem.length()).append('-').append(i).append("\"}");
        }
        return "{\"stem\":\"" + stem + "\",\"explanation\":\"Nguồn nói rõ điều này.\",\"options\":[" + list + "],"
                + "\"correct\":\"" + correct + "\"" + (evidence == null ? "" : ",\"evidence\":\"" + evidence + "\"") + "}";
    }

    private static String fill(String stem, String answer, String evidence) {
        return "{\"stem\":\"" + stem + "\",\"explanation\":\"Nguồn nói rõ điều này.\",\"accepted\":[\"" + answer + "\"]"
                + (evidence == null ? "" : ",\"evidence\":\"" + evidence + "\"") + "}";
    }

    private static String tfng(String stem, String correct, String evidence) {
        return "{\"stem\":\"" + stem + "\",\"explanation\":\"Nguồn nói rõ điều này.\",\"options\":["
                + "{\"optionKey\":\"TRUE\",\"content\":\"True\"},{\"optionKey\":\"FALSE\",\"content\":\"False\"},"
                + "{\"optionKey\":\"NOT_GIVEN\",\"content\":\"Not Given\"}],\"correct\":\"" + correct + "\""
                + (evidence == null ? "" : ",\"evidence\":\"" + evidence + "\"") + "}";
    }

    private static String reasonOf(SourceQuestionWriter.Written written) {
        return written.rejected().get(0).path("reason").asText();
    }

    @Test
    void keepsAQuestionAndItsEvidenceWhenTheQuoteIsInTheSourceWhateverTheLetterCaseAndPunctuation() {
        var written = write(fill("When does the course begin? ______", "June", "the cooking course starts in june and runs"),
                QuestionType.FILL_IN_BLANK, Skill.READING, 3);

        assertThat(written.accepted()).hasSize(1);
        assertThat(written.accepted().get(0).path("evidence").asText()).isEqualTo("the cooking course starts in june and runs");
        assertThat(written.accepted().get(0).path("itemId").asText()).isNotBlank();
    }

    @Test
    void rejectsEvidenceThatIsNotInTheSourceIsTooShortOrMissing() {
        for (String evidence : new String[] {"the course lasts for ten weeks", "in June", null}) {
            var written = write(fill("When does the course begin? ______", "June", evidence),
                    QuestionType.FILL_IN_BLANK, Skill.READING, 3);
            assertThat(written.accepted()).as(String.valueOf(evidence)).isEmpty();
            assertThat(reasonOf(written)).isEqualTo("EVIDENCE_NOT_IN_SOURCE");
        }
    }

    @Test
    void aNotGivenAnswerNeedsNoEvidenceAndStoresNone() {
        var written = write(tfng("The course is taught by a famous chef.", "NOT_GIVEN",
                "the cooking course starts in june"), QuestionType.TRUE_FALSE_NOT_GIVEN, Skill.READING, 3);

        assertThat(written.accepted()).hasSize(1);
        assertThat(written.accepted().get(0).has("evidence")).isFalse();
        assertThat(write(tfng("The course is taught by a famous chef.", "NOT_GIVEN", null),
                QuestionType.TRUE_FALSE_NOT_GIVEN, Skill.READING, 3).accepted()).hasSize(1);
    }

    @Test
    void aTrueOrFalseAnswerStillNeedsEvidence() {
        var written = write(tfng("Lessons cost 24 pounds.", "TRUE", null), QuestionType.TRUE_FALSE_NOT_GIVEN, Skill.READING, 3);

        assertThat(written.accepted()).isEmpty();
        assertThat(reasonOf(written)).isEqualTo("EVIDENCE_NOT_IN_SOURCE");
    }

    @Test
    void aReadingChoiceQuestionNeedsFourOptionsAndAListeningOneThree() {
        String evidence = "lessons cost 24 pounds";
        assertThat(write(choice("What do lessons cost?", evidence, 4, "B"), QuestionType.MULTIPLE_CHOICE, Skill.READING, 3).accepted()).hasSize(1);
        assertThat(write(choice("What do lessons cost?", evidence, 3, "B"), QuestionType.MULTIPLE_CHOICE, Skill.LISTENING, 3).accepted()).hasSize(1);

        var tooFew = write(choice("What do lessons cost?", evidence, 3, "B"), QuestionType.MULTIPLE_CHOICE, Skill.READING, 3);
        var tooMany = write(choice("What do lessons cost?", evidence, 4, "B"), QuestionType.MULTIPLE_CHOICE, Skill.LISTENING, 3);
        assertThat(tooFew.accepted()).isEmpty();
        assertThat(reasonOf(tooFew)).isEqualTo("BAD_OPTION_COUNT");
        assertThat(reasonOf(tooMany)).isEqualTo("BAD_OPTION_COUNT");
    }

    @Test
    void rejectsATypedAnswerOfMoreThanThreeWords() {
        var written = write(fill("What does each student receive? ______", "a recipe book on", "every student receives a recipe book"),
                QuestionType.FILL_IN_BLANK, Skill.READING, 3);

        assertThat(written.accepted()).isEmpty();
        assertThat(reasonOf(written)).isEqualTo("ANSWER_TOO_LONG");
    }

    @Test
    void dropsASecondQuestionThatAsksForTheSameAnswerInOtherWords() {
        var written = write(fill("What time does the cooking course start? ______", "June", "the cooking course starts in june") + ","
                + fill("When does the cooking course start? ______", "June", "the cooking course starts in june"),
                QuestionType.FILL_IN_BLANK, Skill.READING, 3);

        assertThat(written.accepted()).hasSize(1);
        assertThat(reasonOf(written)).isEqualTo("DUPLICATE_IN_DRAFT");
    }

    @Test
    void dropsAQuestionThatRepeatsOneAlreadyInTheSection() {
        var existing = List.of(new KnownQuestion("What time does the cooking course start? ______", List.of("June")));
        var written = writer.write("{\"items\":[" + fill("When does the cooking course start? ______", "June",
                        "the cooking course starts in june") + "]}",
                new SourceQuestionWriter.Context(QuestionType.FILL_IN_BLANK, Skill.READING, SOURCE, existing, 3));

        assertThat(reasonOf(written)).isEqualTo("DUPLICATE_IN_SECTION:1");
    }

    @Test
    void dropsAPackQuestionTheBankOfItsPointAlreadyAsksBeforeCountingItAgainstTheRequest() {
        UUID point = UUID.randomUUID();
        var reads = new java.util.concurrent.atomic.AtomicInteger();
        String banked = fill("When does the cooking course start? ______", "June", "the cooking course starts in june")
                .replaceFirst("\\{", "{\"knowledge\":\"K1\",");
        String fresh = fill("How long does the course run? ______", "six weeks", "runs for six weeks")
                .replaceFirst("\\{", "{\"knowledge\":\"K1\",");

        var written = writer.write("{\"items\":[" + banked + "," + fresh + "]}", new SourceQuestionWriter.Context(
                QuestionType.FILL_IN_BLANK, Skill.READING, SOURCE, List.of(), 1, List.of(point), Set.of(), points -> {
                    reads.incrementAndGet();
                    return List.of(new com.ieltspath.content.application.port.BankQuestion(point,
                            "When does the cooking course start? ______", "[]", "{\"accepted\":[\"June\"]}"));
                }));

        assertThat(written.accepted()).hasSize(1);
        assertThat(reasonOf(written)).isEqualTo("DUPLICATE_STEM");
        assertThat(reads).hasValue(1);
    }

    @Test
    void keepsOnlyAsManyQuestionsAsRequestedAndRemovesWhatTheModelWasNotAskedFor() {
        var withDistractors = choice("What do lessons cost?", "lessons cost 24 pounds", 4, "B")
                .replace("\"correct\"", "\"distractors\":{\"A\":\"SOME_CODE\"},\"correct\"");
        var written = write(withDistractors + "," + fill("When does the course begin? ______", "June", "the cooking course starts in june"),
                QuestionType.MULTIPLE_CHOICE, Skill.READING, 1);

        assertThat(written.accepted()).hasSize(1);
        assertThat(written.received()).isEqualTo(2);
        JsonNode stored = written.accepted().get(0);
        assertThat(stored.path("answerSpec").has("distractors")).isFalse();
    }

    @Test
    void keepsOnlyTheOfferedCodesThatSitOnAWrongOptionAndNeverDropsTheQuestionForOne() {
        String question = choice("What do lessons cost?", "lessons cost 24 pounds", 4, "B").replace("\"correct\"",
                "\"distractors\":{\"A\":\"KEYWORD_MATCH_ONLY\",\"B\":\"KEYWORD_MATCH_ONLY\",\"C\":\"MADE_UP\",\"Z\":\"KEYWORD_MATCH_ONLY\"},\"correct\"");

        var written = writer.write("{\"items\":[" + question + "]}", new SourceQuestionWriter.Context(QuestionType.MULTIPLE_CHOICE,
                Skill.READING, SOURCE, List.of(), 1, List.of(), Set.of("KEYWORD_MATCH_ONLY")));

        assertThat(written.accepted()).hasSize(1);
        JsonNode stored = written.accepted().get(0);
        // The option that was written as A keeps its code, wherever it now stands.
        assertThat(stored.path("answerSpec").path("distractors")).hasSize(1);
        assertThat(contentOf(stored, stored.path("answerSpec").path("distractors").fieldNames().next())).endsWith("-0");
    }

    private static String contentOf(JsonNode item, String key) {
        for (JsonNode option : item.path("options")) {
            if (key.equals(option.path("optionKey").asText())) return option.path("content").asText();
        }
        return "";
    }

    @Test
    void spreadsTheCorrectAnswerOverTheLettersAndKeepsItsText() {
        String[] stems = {"What do lessons cost?", "When does the course begin, according to the text?",
                "How long does the whole course run?", "What is every student handed at the start?"};
        StringBuilder items = new StringBuilder();
        for (String stem : stems) {
            items.append(items.isEmpty() ? "" : ",").append(choice(stem, "lessons cost 24 pounds", 4, "A"));
        }

        var written = write(items.toString(), QuestionType.MULTIPLE_CHOICE, Skill.READING, 4);

        assertThat(written.accepted()).hasSize(4);
        assertThat(written.accepted()).extracting(item -> item.path("answerSpec").path("correct").asText())
                .containsExactlyInAnyOrder("A", "B", "C", "D");
        written.accepted().forEach(item ->
                assertThat(contentOf(item, item.path("answerSpec").path("correct").asText())).endsWith("-0"));
    }

    @Test
    void leavesTheOrderWhenTheExplanationNamesTheLettersOrAnOptionDependsOnItsPlace() {
        for (int attempt = 0; attempt < 6; attempt++) {
            String named = choice("What do lessons cost" + "?".repeat(attempt + 1), "lessons cost 24 pounds", 4, "A")
                    .replace("Nguồn nói rõ điều này.", "A đúng, còn B, C và D trái với bài.");
            String bound = choice("What do lessons cost" + "?".repeat(attempt + 1), "lessons cost 24 pounds", 4, "A")
                    .replaceFirst("option \\d+-3", "None of the above");
            for (String question : new String[] {named, bound}) {
                var written = write(question, QuestionType.MULTIPLE_CHOICE, Skill.READING, 1);
                assertThat(written.accepted().get(0).path("answerSpec").path("correct").asText()).isEqualTo("A");
            }
        }
    }

    @Test
    void countsRejectionsByReasonForTheLog() {
        var written = write(fill("When does the course begin? ______", "June", null) + ","
                + fill("How long is the course? ______", "six weeks", null), QuestionType.FILL_IN_BLANK, Skill.READING, 3);

        assertThat(written.reasons()).containsEntry("EVIDENCE_NOT_IN_SOURCE", 2);
    }

    @Test
    void failsOnARepliesThatIsNotJsonOrHasNoItemList() {
        var context = new SourceQuestionWriter.Context(QuestionType.FILL_IN_BLANK, Skill.READING, SOURCE, List.of(), 3);
        for (String reply : new String[] {"not json", "{\"other\":[]}", null}) {
            assertThatThrownBy(() -> writer.write(reply, context))
                    .isInstanceOfSatisfying(ContentGenerationException.class,
                            failure -> assertThat(failure.code()).isEqualTo(ContentGenerationException.INVALID_REPLY));
        }
    }
}
