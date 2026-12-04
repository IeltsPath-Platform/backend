package com.ieltspath.community.application.result;

import com.ieltspath.community.domain.aggregate.Post;
import com.ieltspath.community.domain.vo.ContentStatus;
import com.ieltspath.community.domain.vo.PostCategory;
import com.ieltspath.community.domain.vo.PostKind;
import com.ieltspath.community.domain.vo.ReactionType;
import com.ieltspath.community.domain.vo.ShareCard;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public record PostResult(
        UUID id,
        UUID authorId,
        PostCategory category,
        String title,
        String body,
        ContentStatus status,
        Map<ReactionType, Long> reactions,
        Instant createdAt,
        Instant updatedAt,
        java.util.List<String> imageUrls, String videoUrl, java.math.BigDecimal targetBand,
        com.ieltspath.community.domain.vo.PostBackground background,
        PublicProfile author, Map<ReactionType,Long> reactionCounts, ReactionType myReaction,
        long commentCount, boolean bookmarkedByMe, boolean followingAuthor,
        PostKind kind, ShareCard share, List<PublicProfile> recentReactors
) {
    public PostResult(UUID id,UUID authorId,PostCategory category,String title,String body,ContentStatus status,
            Map<ReactionType,Long> reactions,Instant createdAt,Instant updatedAt) {
        this(id,authorId,category,title,body,status,reactions,createdAt,updatedAt,java.util.List.of(),null,null,null,
                PublicProfile.anonymous(authorId),reactions,null,0,false,false,PostKind.FREE,null,List.of());
    }

    public PostResult {
        reactions = Map.copyOf(reactions);
        kind = kind == null ? PostKind.FREE : kind;
        recentReactors = recentReactors == null ? List.of() : List.copyOf(recentReactors);
    }

    /** {@code people} holds the profiles of the author and of the recent reactors, fetched in one call. */
    public PostResult withDetails(PublicProfile profile, com.ieltspath.community.domain.vo.PostInteractions details,
                                  Map<UUID, PublicProfile> people) {
        List<PublicProfile> reactors = details.recentReactorIds().stream()
                .map(reactor -> people.getOrDefault(reactor, PublicProfile.anonymous(reactor))).toList();
        return new PostResult(id,authorId,category,title,body,status,details.reactionCounts(),createdAt,updatedAt,
            imageUrls,videoUrl,targetBand,background,profile,details.reactionCounts(),details.myReaction(),details.commentCount(),
            details.bookmarkedByMe(),details.followingAuthor(),kind,share,reactors);
    }

    public PostResult withDetails(PublicProfile profile, com.ieltspath.community.domain.vo.PostInteractions details) {
        return withDetails(profile, details, Map.of());
    }

    public static PostResult from(Post post, Map<ReactionType, Long> reactions) {
        return new PostResult(
                post.getId(), post.getAuthorId(), post.getCategory(), post.getTitle(), post.getBody(),
                post.getStatus(), reactions, post.getCreatedAt(), post.getUpdatedAt(),
                post.getImageUrls(),post.getVideoUrl(),post.getTargetBand(),post.getBackground(),PublicProfile.anonymous(post.getAuthorId()),
                reactions,null,0,false,false,post.getKind(),post.getShare(),List.of()
        );
    }
}
