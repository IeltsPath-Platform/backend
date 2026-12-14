package com.ieltspath.game.application.usecase;

import com.ieltspath.game.application.port.WordlyWordProvider;
import com.ieltspath.game.domain.vo.RoomGame;
import com.ieltspath.game.domain.vo.WordlyAnswerLength;
import org.springframework.stereotype.Service;

/** The topics a room can choose and how many words each level and topic holds, from Library. */
@Service
public class GetWordFiltersUseCase {
    private final WordlyWordProvider words;

    public GetWordFiltersUseCase(WordlyWordProvider words) {
        this.words = words;
    }

    /** Counts the words the game can use as answers; without a game it counts every word. */
    public WordlyWordProvider.Filters execute(RoomGame game) {
        return game == RoomGame.WORDLY ? words.filters(WordlyAnswerLength.MIN, WordlyAnswerLength.MAX) : words.filters();
    }
}
