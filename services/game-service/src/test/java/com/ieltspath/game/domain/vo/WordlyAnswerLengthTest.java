package com.ieltspath.game.domain.vo;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class WordlyAnswerLengthTest {
    @ParameterizedTest
    @ValueSource(strings = {"AIR", "BOOK", "CAPTAIN"})
    void acceptsThreeToSevenLetters(String answer) {
        assertTrue(WordlyAnswerLength.allows(answer));
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "TV", "EDUCATED"})
    void refusesShorterAndLongerWords(String answer) {
        assertFalse(WordlyAnswerLength.allows(answer));
    }

    @Test
    void refusesAMissingWord() {
        assertFalse(WordlyAnswerLength.allows(null));
    }
}
