package com.ieltspath.game.domain.vo;

/**
 * How long a Wordly answer may be. The board has one column per letter and one more row than letters, so longer words
 * do not fit a screen. Only answers are limited: a guess is checked against the whole dictionary.
 */
public final class WordlyAnswerLength {
    public static final int MIN = 3;
    public static final int MAX = 7;

    private WordlyAnswerLength() {}

    public static boolean allows(String answer) {
        return answer != null && answer.length() >= MIN && answer.length() <= MAX;
    }
}
