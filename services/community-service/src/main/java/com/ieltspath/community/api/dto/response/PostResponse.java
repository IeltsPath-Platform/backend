package com.ieltspath.community.api.dto.response;

import com.ieltspath.community.application.result.PostResult;
import com.ieltspath.community.application.result.PublicProfile;
import com.ieltspath.community.domain.vo.ContentStatus;
import com.ieltspath.community.domain.vo.PostCategory;
import com.ieltspath.community.domain.vo.PostKind;
import com.ieltspath.community.domain.vo.ReactionType;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * A post as the client renders it. A share card ({@code kind = TEMPLATE}) carries {@code share}; the client builds the
 * title, icon and words from {@code share.code}. The free-post fields stay for older clients and are empty on cards.
 */
public record PostResponse(
        UUID id,
        UUID authorId,
        PostCategory category,
        String title,
        String body,
        ContentStatus status,
        Map<ReactionType, Long> reactions,
        Instant createdAt,
        Instant updatedAt,
        java.util.List<String> imageUrls,String videoUrl,java.math.BigDecimal targetBand,
        com.ieltspath.community.domain.vo.PostBackground background,
        PublicProfile author,Map<ReactionType,Long> reactionCounts,
        ReactionType myReaction,long commentCount,boolean bookmarkedByMe,boolean followingAuthor,
        PostKind kind, Share share, List<PublicProfile> recentReactors
) {
    /** The achievement on a share card; {@code value} is null for an achievement that counts nothing. */
    public record Share(String type, String code, Integer value, Instant achievedAt) {}

    public static PostResponse from(PostResult result) {
        var card = result.share();
        return new PostResponse(
                result.id(), result.authorId(), result.category(), result.title(), result.body(),
                result.status(), result.reactions(), result.createdAt(), result.updatedAt(),
                result.imageUrls(),result.videoUrl(),result.targetBand(),result.background(),result.author(),result.reactionCounts(),
                result.myReaction(),result.commentCount(),result.bookmarkedByMe(),result.followingAuthor(),
                result.kind(), card == null ? null : new Share(card.type(), card.code(), card.value(), card.achievedAt()),
                result.recentReactors()
        );
    }
}
