package com.ieltspath.content.domain.vo;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import static org.assertj.core.api.Assertions.assertThat;

class PackageTypeQuestionPurposeTest {

    @ParameterizedTest
    @CsvSource({
            "MOCK_TEST,EXAM", "PRACTICE_TEST,EXAM", "PLACEMENT_TEST,PLACEMENT",
            "PRACTICE_SET,LEARNING", "TOPIC_TEST,LEARNING", "COURSE_TEST,LEARNING", "LESSON,LEARNING"
    })
    void eachPackageTypeNamesThePurposeItsQuestionsMustHave(PackageType type, QuestionPurpose purpose) {
        assertThat(type.questionPurpose()).isEqualTo(purpose);
    }

}
