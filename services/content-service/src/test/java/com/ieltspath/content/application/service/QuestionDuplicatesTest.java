package com.ieltspath.content.application.service;

import com.ieltspath.content.domain.vo.QuestionType;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class QuestionDuplicatesTest {
    private static final String SENTENCE = "Which sentence is correct?";
    private static final String START = "When does the cooking course start?";
    private static final String BEGIN = "When does the cooking course begin?";

    private static KnownQuestion asked(String stem, String... answers) {
        return new KnownQuestion(stem, List.of(answers));
    }

    @Test
    void aLessonChoiceQuestionNeedsTheSameAnswerAsWellAsTheSameStem() {
        var bank = List.of(asked(SENTENCE, "She has gone."));

        assertThat(QuestionDuplicates.inLesson(asked(SENTENCE, "They were late."), bank, QuestionType.MULTIPLE_CHOICE)).isFalse();
        assertThat(QuestionDuplicates.inLesson(asked(SENTENCE, "she has gone"), bank, QuestionType.MULTIPLE_CHOICE)).isTrue();
    }

    @Test
    void aLessonChoiceQuestionWithoutAReadableAnswerIsComparedByItsStem() {
        assertThat(QuestionDuplicates.inLesson(asked(SENTENCE, "She has gone."), List.of(asked(SENTENCE)),
                QuestionType.MULTIPLE_CHOICE)).isTrue();
    }

    @Test
    void aTypedLessonQuestionIsComparedByItsStemAlone() {
        assertThat(QuestionDuplicates.inLesson(asked(START, "June"), List.of(asked(START, "May")),
                QuestionType.FILL_IN_BLANK)).isTrue();
    }

    @Test
    void aSourceChoiceQuestionNeedsTheSameAnswer() {
        assertThat(ofSource(asked(START, "In May"), asked(START, "In June"), QuestionType.MULTIPLE_CHOICE)).isFalse();
        assertThat(ofSource(asked(BEGIN, "In June"), asked(START, "In June"), QuestionType.MULTIPLE_CHOICE)).isTrue();
        assertThat(ofSource(asked(START), asked(START, "In June"), QuestionType.MULTIPLE_CHOICE)).isTrue();
    }

    @Test
    void aSourceTypedQuestionRepeatsOnAnAlmostSameStemOrASimilarStemWithTheSameAnswer() {
        assertThat(ofSource(asked(START, "May"), asked(START, "June"), QuestionType.FILL_IN_BLANK)).isTrue();
        assertThat(ofSource(asked(BEGIN, "June"), asked(START, "June"), QuestionType.FILL_IN_BLANK)).isTrue();
        assertThat(ofSource(asked(BEGIN, "May"), asked(START, "June"), QuestionType.FILL_IN_BLANK)).isFalse();
    }

    @Test
    void aPackQuestionRepeatsTheBankOnlyWithAnAlmostSameStemAndTheSameAnswer() {
        var bank = List.of(asked(START, "June"));

        assertThat(inBank(asked(START, "june"), bank, QuestionType.FILL_IN_BLANK)).isTrue();
        assertThat(inBank(asked(START, "May"), bank, QuestionType.FILL_IN_BLANK)).isFalse();
        assertThat(inBank(asked(BEGIN, "June"), bank, QuestionType.FILL_IN_BLANK)).isFalse();
        assertThat(inBank(asked(START), bank, QuestionType.FILL_IN_BLANK)).isFalse();
        assertThat(inBank(asked(START), bank, QuestionType.TRUE_FALSE_NOT_GIVEN)).isTrue();
    }

    private static boolean ofSource(KnownQuestion left, KnownQuestion right, QuestionType type) {
        return QuestionDuplicates.ofSource(left, right, type, .8, .5);
    }

    private static boolean inBank(KnownQuestion candidate, List<KnownQuestion> bank, QuestionType type) {
        return QuestionDuplicates.inBank(candidate, bank, type, .8);
    }
}