package com.ieltspath.content.application.service;

import com.ieltspath.content.domain.aggregate.ErrorType;
import com.ieltspath.content.domain.repository.ErrorTypeRepository;
import com.ieltspath.content.domain.vo.ErrorCategory;
import com.ieltspath.content.domain.vo.QuestionType;
import com.ieltspath.content.domain.vo.Skill;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class WrongOptionCodesTest {
    private final ErrorTypeRepository errorTypes = mock(ErrorTypeRepository.class);

    private static ErrorType error(String code, ErrorCategory category, String... skills) {
        ErrorType error = mock(ErrorType.class);
        when(error.getCode()).thenReturn(code);
        when(error.getCategory()).thenReturn(category);
        when(error.getSkills()).thenReturn(List.of(skills));
        return error;
    }

    private List<String> offered(Skill skill, QuestionType type) {
        return WrongOptionCodes.offered(errorTypes, skill, type).stream().map(ErrorType::getCode).toList();
    }

    @Test
    void offersTheCodesOfTheSkillAndThoseAnAuthorAddedByCategoryOnly() {
        List<ErrorType> all = List.of(error("WRONG_SPEAKER", ErrorCategory.LISTENING_STRATEGY, "LISTENING"),
                error("SPELLING", ErrorCategory.SPELLING_NUMBER), error("PLURAL_FORM", ErrorCategory.SPELLING_NUMBER),
                error("MISHEARD_LETTER", ErrorCategory.LISTENING_STRATEGY), error("TENSE", ErrorCategory.GRAMMAR, "WRITING"),
                error("PARAPHRASE_TRAP", ErrorCategory.READING_STRATEGY, "READING"),
                error("TFNG_NG_AS_FALSE", ErrorCategory.READING_STRATEGY, "READING"));
        when(errorTypes.findApprovedActive()).thenReturn(all);

        assertThat(offered(Skill.LISTENING, QuestionType.MULTIPLE_CHOICE)).containsExactly("MISHEARD_LETTER", "SPELLING", "WRONG_SPEAKER");
        assertThat(offered(Skill.READING, QuestionType.MULTIPLE_CHOICE)).containsExactly("PARAPHRASE_TRAP");
        assertThat(offered(Skill.READING, QuestionType.TRUE_FALSE_NOT_GIVEN)).isEmpty();
        assertThat(offered(Skill.LISTENING, QuestionType.FILL_IN_BLANK)).isEmpty();
    }
}
