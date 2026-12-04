package com.ieltspath.community.domain.vo;

import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * What the viewer sees around a post: reactions by type, the viewer's own, the latest people who reacted (newest first,
 * at most three, for the "X and others liked this" line) and whether the viewer follows the author. Comment count and
 * bookmark belong to the retired free posts and stay zero and false on share cards.
 */
public record PostInteractions(Map<ReactionType, Long> reactionCounts, ReactionType myReaction, long commentCount,
                               boolean bookmarkedByMe, boolean followingAuthor, List<UUID> recentReactorIds) {
    public PostInteractions {
        // Every cheer a card takes is listed, at zero when nobody gave it, so clients can draw all four buttons.
        var counts = new java.util.EnumMap<ReactionType, Long>(ReactionType.class);
        for (var type : ReactionType.values()) {
            if (type.cheer()) counts.put(type, 0L);
        }
        counts.putAll(reactionCounts);
        reactionCounts = java.util.Collections.unmodifiableMap(counts);
        recentReactorIds = recentReactorIds == null ? List.of() : List.copyOf(recentReactorIds);
    }

    public PostInteractions(Map<ReactionType, Long> reactionCounts, ReactionType myReaction, long commentCount,
                            boolean bookmarkedByMe, boolean followingAuthor) {
        this(reactionCounts, myReaction, commentCount, bookmarkedByMe, followingAuthor, List.of());
    }

    public static PostInteractions empty() {
        return new PostInteractions(Map.of(), null, 0, false, false, List.of());
    }
}
