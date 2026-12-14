package com.ieltspath.content.application.service;

import com.ieltspath.content.application.port.BankQuestion;
import com.ieltspath.content.domain.vo.QuestionType;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * When a new question repeats another one. "Same answer" means a shared accepted answer, or correct options with the same
 * text. Generation, editing and approval call the same method, so a question that passes one passes the others.
 */
public final class QuestionDuplicates {
    private QuestionDuplicates() {
    }

    /** The bank questions in the shape the rules compare; the list can be added to. */
    public static List<KnownQuestion> known(Collection<BankQuestion> bank) {
        List<KnownQuestion> known = new ArrayList<>(bank.size());
        for (BankQuestion question : bank) {
            known.add(KnownQuestion.ofStored(question.stem(), question.optionsJson(), question.answerSpecJson()));
        }
        return known;
    }

    /** The bank questions of each knowledge point, in the shape the rules compare. */
    public static Map<UUID, List<KnownQuestion>> knownByPoint(Collection<BankQuestion> bank) {
        return bank.stream().collect(Collectors.groupingBy(BankQuestion::knowledgePointId,
                Collectors.mapping(question -> KnownQuestion.ofStored(question.stem(), question.optionsJson(),
                        question.answerSpecJson()), Collectors.toList())));
    }

    /**
     * A lesson question written from a knowledge point alone: almost the same stem. A multiple choice question must also
     * have the same answer, since "Which sentence is correct?" asks something else under other options.
     */
    public static boolean inLesson(KnownQuestion candidate, Collection<KnownQuestion> others, QuestionType type) {
        return others.stream().anyMatch(other -> QuestionSimilarity.nearDuplicate(candidate.stem(), List.of(other.stem()))
                && (type != QuestionType.MULTIPLE_CHOICE || lacksAnswer(candidate, other) || sameAnswer(candidate, other)));
    }

    /**
     * A question written from a source, against its section, the bank of its lesson point or the same reply. A similar
     * stem with the same answer repeats it. An almost identical stem does too, except for a multiple choice question,
     * whose stem says little on its own. A true/false/not-given answer is one of three keys, so only its stem counts.
     */
    public static boolean ofSource(KnownQuestion candidate, KnownQuestion other, QuestionType type,
                                   double duplicateThreshold, double sameAnswerThreshold) {
        double similarity = QuestionSimilarity.jaccard(candidate.stem(), other.stem());
        if (type == QuestionType.TRUE_FALSE_NOT_GIVEN) return similarity >= duplicateThreshold;
        if (type == QuestionType.MULTIPLE_CHOICE) {
            return lacksAnswer(candidate, other) ? similarity >= duplicateThreshold
                    : similarity >= sameAnswerThreshold && sameAnswer(candidate, other);
        }
        return similarity >= duplicateThreshold || similarity >= sameAnswerThreshold && sameAnswer(candidate, other);
    }

    /**
     * A test pack question against the bank of its knowledge point. A pack reuses the wording of its task type, so an
     * almost identical stem only counts together with the same answer; without an answer to compare it is not a repeat.
     */
    public static boolean inBank(KnownQuestion candidate, Collection<KnownQuestion> bank, QuestionType type,
                                 double duplicateThreshold) {
        return bank.stream().anyMatch(other -> QuestionSimilarity.jaccard(candidate.stem(), other.stem()) >= duplicateThreshold
                && (type == QuestionType.TRUE_FALSE_NOT_GIVEN || sameAnswer(candidate, other)));
    }

    private static boolean lacksAnswer(KnownQuestion left, KnownQuestion right) {
        return left.answers().isEmpty() || right.answers().isEmpty();
    }

    private static boolean sameAnswer(KnownQuestion left, KnownQuestion right) {
        Set<String> known = new HashSet<>();
        for (String answer : left.answers()) known.add(QuestionSimilarity.normalize(answer));
        known.remove("");
        for (String answer : right.answers()) {
            if (known.contains(QuestionSimilarity.normalize(answer))) return true;
        }
        return false;
    }
}