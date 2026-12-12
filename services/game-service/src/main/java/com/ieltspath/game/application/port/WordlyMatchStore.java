package com.ieltspath.game.application.port;
import com.ieltspath.game.application.result.CurrentWordResult;
import java.util.List;
import java.util.UUID;
import java.time.Instant;
import java.util.Optional;
public interface WordlyMatchStore {
    void initialize(UUID matchId,List<WordlyWordProvider.Word> words,List<UUID> players,Instant now,boolean timed);
    String prepareDictionary(List<WordlyWordProvider.Word> words);
    void attachDictionary(UUID matchId,String version);
    /** The answers an endless match continues with, as a version made by {@link #prepareDictionary}. */
    void attachAnswerPool(UUID matchId,String version);
    Optional<CurrentWordResult> current(UUID matchId,UUID userId);
}
