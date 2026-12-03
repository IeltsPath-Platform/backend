package com.ieltspath.community.domain.vo;

import java.util.Collections;
import java.util.EnumMap;
import java.util.Map;

public record CommentInteractions(Map<ReactionType, Long> reactionCounts, ReactionType myReaction) {
    public CommentInteractions {
        // Comments are retired with free posts; they only ever held the four original reaction types.
        var counts = new EnumMap<ReactionType, Long>(ReactionType.class);
        for (var type : new ReactionType[]{ReactionType.LIKE, ReactionType.LOVE, ReactionType.HELPFUL, ReactionType.ACCURATE}) {
            counts.put(type, reactionCounts.getOrDefault(type, 0L));
        }
        reactionCounts = Collections.unmodifiableMap(counts);
    }

    public static CommentInteractions empty() {
        return new CommentInteractions(Map.of(), null);
    }
}
