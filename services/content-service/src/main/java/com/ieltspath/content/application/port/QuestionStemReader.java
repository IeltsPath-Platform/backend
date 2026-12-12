package com.ieltspath.content.application.port;

import java.util.Collection;
import java.util.List;
import java.util.UUID;

/** Reads the questions knowledge points already have, so a draft does not repeat them. */
public interface QuestionStemReader {

    /** The stems of every version of every question tied to the knowledge point, newest first: what a prompt shows. */
    List<String> stemsOf(UUID knowledgePointId);

    /** Every version of every question tied to any of the knowledge points, newest first, in one read. */
    List<BankQuestion> questionsOf(Collection<UUID> knowledgePointIds);
}