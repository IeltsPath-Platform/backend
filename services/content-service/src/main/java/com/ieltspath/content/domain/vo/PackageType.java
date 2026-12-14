package com.ieltspath.content.domain.vo;

public enum PackageType {
    MOCK_TEST,
    PLACEMENT_TEST,
    PRACTICE_SET,
    PRACTICE_TEST,
    LESSON,
    /** A topic's final test; created only by seed, always attached to a topic. */
    TOPIC_TEST,
    /** A course's final test; created only by seed, always attached to a course. */
    COURSE_TEST;

    /**
     * The purpose every question of this kind of package must have. Creating a question from an AI draft and
     * publishing the package both read it here, so the two cannot disagree.
     */
    public QuestionPurpose questionPurpose() {
        return switch (this) {
            case MOCK_TEST, PRACTICE_TEST -> QuestionPurpose.EXAM;
            case PLACEMENT_TEST -> QuestionPurpose.PLACEMENT;
            case PRACTICE_SET, TOPIC_TEST, COURSE_TEST, LESSON -> QuestionPurpose.LEARNING;
        };
    }

    public String codeAbbreviation() {
        return switch (this) {
            case PRACTICE_SET -> "PS";
            case TOPIC_TEST -> "TT";
            case COURSE_TEST -> "CT";
            case PRACTICE_TEST -> "PT";
            case MOCK_TEST -> "MT";
            case PLACEMENT_TEST -> "PL";
            case LESSON -> "LS";
        };
    }
}

