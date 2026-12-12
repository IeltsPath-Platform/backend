package com.ieltspath.content.application.port;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.UUID;
import java.util.function.Function;

/** A bank kept in memory: stems without options or answers, plus any whole question a test adds. */
public class FakeQuestionStemReader implements QuestionStemReader {

    private final Function<UUID, List<String>> stems;
    private final List<BankQuestion> questions = new ArrayList<>();

    public FakeQuestionStemReader(Function<UUID, List<String>> stems) {
        this.stems = stems;
    }

    /** A question with its options and answer, as the bank stores it. */
    public void add(UUID knowledgePointId, String stem, String optionsJson, String answerSpecJson) {
        questions.add(new BankQuestion(knowledgePointId, stem, optionsJson, answerSpecJson));
    }

    @Override
    public List<String> stemsOf(UUID knowledgePointId) {
        List<String> all = new ArrayList<>(stems.apply(knowledgePointId));
        questions.stream().filter(question -> question.knowledgePointId().equals(knowledgePointId))
                .forEach(question -> all.add(question.stem()));
        return all;
    }

    @Override
    public List<BankQuestion> questionsOf(Collection<UUID> knowledgePointIds) {
        List<BankQuestion> all = new ArrayList<>();
        for (UUID id : knowledgePointIds) {
            stems.apply(id).forEach(stem -> all.add(new BankQuestion(id, stem, null, null)));
            questions.stream().filter(question -> question.knowledgePointId().equals(id)).forEach(all::add);
        }
        return all;
    }
}