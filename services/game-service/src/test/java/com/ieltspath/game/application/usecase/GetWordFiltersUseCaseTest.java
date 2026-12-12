package com.ieltspath.game.application.usecase;

import static org.mockito.Mockito.*;

import com.ieltspath.game.application.port.WordlyWordProvider;
import com.ieltspath.game.domain.vo.RoomGame;
import org.junit.jupiter.api.Test;

class GetWordFiltersUseCaseTest {
    private final WordlyWordProvider words = mock(WordlyWordProvider.class);
    private final GetWordFiltersUseCase filters = new GetWordFiltersUseCase(words);

    @Test
    void wordlyCountsOnlyWordsItCanUseAsAnswers() {
        filters.execute(RoomGame.WORDLY);
        verify(words).filters(3, 7);
        verifyNoMoreInteractions(words);
    }

    @Test
    void rocketAndCallersThatNameNoGameCountEveryWord() {
        filters.execute(RoomGame.ROCKET);
        filters.execute(null);
        verify(words, times(2)).filters();
        verifyNoMoreInteractions(words);
    }
}
