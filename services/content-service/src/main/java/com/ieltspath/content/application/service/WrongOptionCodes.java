package com.ieltspath.content.application.service;

import com.ieltspath.content.domain.aggregate.ErrorType;
import com.ieltspath.content.domain.repository.ErrorTypeRepository;
import com.ieltspath.content.domain.vo.ErrorCategory;
import com.ieltspath.content.domain.vo.QuestionType;
import com.ieltspath.content.domain.vo.Skill;

import java.util.Comparator;
import java.util.List;
import java.util.Set;

/**
 * The error codes the model may give to the wrong options of a multiple choice question written from a source: what a
 * learner got wrong by choosing that option. Typed answers are classified when the learner answers, and the traps of a
 * true/false/not-given question are filled in when the question is created, so neither needs codes from the model.
 */
final class WrongOptionCodes {
    /** The traps of true/false/not-given questions: they mean nothing on a question with other options. */
    private static final String TRUE_FALSE_PREFIX = "TFNG_";
    /** Misheard letters and numbers are what Listening options are often built on; these codes carry no skill. */
    private static final Set<String> ALSO_LISTENING = Set.of("SPELLING", "NUMBER_FORMAT");

    private WrongOptionCodes() {
    }

    /** Approved, active codes of the skill, by code so the same catalogue always gives the same prompt. */
    static List<ErrorType> offered(ErrorTypeRepository errorTypes, Skill skill, QuestionType type) {
        if (type != QuestionType.MULTIPLE_CHOICE) return List.of();
        return errorTypes.findApprovedActive().stream()
                .filter(error -> !error.isFallback() && !error.getCode().startsWith(TRUE_FALSE_PREFIX) && fits(error, skill))
                .sorted(Comparator.comparing(ErrorType::getCode)).toList();
    }

    /** A code an author adds on the error-code page has a category but no skill, so the category counts as well. */
    private static boolean fits(ErrorType error, Skill skill) {
        if (error.getSkills().contains(skill.name())) return true;
        return switch (skill) {
            case READING -> error.getCategory() == ErrorCategory.READING_STRATEGY;
            case LISTENING -> error.getCategory() == ErrorCategory.LISTENING_STRATEGY || ALSO_LISTENING.contains(error.getCode());
            default -> false;
        };
    }
}
