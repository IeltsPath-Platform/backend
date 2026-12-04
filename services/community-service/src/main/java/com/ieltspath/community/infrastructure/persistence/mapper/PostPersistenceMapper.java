package com.ieltspath.community.infrastructure.persistence.mapper;

import com.ieltspath.community.domain.aggregate.Post;
import com.ieltspath.community.domain.vo.PostKind;
import com.ieltspath.community.domain.vo.ShareCard;
import com.ieltspath.community.infrastructure.persistence.entity.PostJpaEntity;
import org.springframework.stereotype.Component;

@Component
public class PostPersistenceMapper {
    public PostJpaEntity toEntity(Post post) {
        PostJpaEntity entity = new PostJpaEntity();
        entity.id = post.getId();
        entity.authorId = post.getAuthorId();
        entity.category = post.getCategory();
        entity.title = post.getTitle();
        entity.body = post.getBody();
        entity.status = post.getStatus();
        entity.createdAt = post.getCreatedAt();
        entity.updatedAt = post.getUpdatedAt();
        entity.version = post.getVersion();
        entity.imageUrls = post.getImageUrls(); entity.videoUrl = post.getVideoUrl(); entity.targetBand = post.getTargetBand();
        entity.background = post.getBackground();
        entity.kind = post.getKind();
        var share = post.getShare();
        if (share != null) {
            entity.shareType = share.type();
            entity.shareCode = share.code();
            entity.shareValue = share.value();
            entity.achievedAt = share.achievedAt();
        }
        return entity;
    }

    public Post toDomain(PostJpaEntity entity) {
        if (entity.kind == PostKind.TEMPLATE) {
            return Post.restoreTemplate(entity.id, entity.authorId,
                    new ShareCard(entity.shareType, entity.shareCode, entity.shareValue, entity.achievedAt),
                    entity.status, entity.createdAt, entity.updatedAt, entity.version);
        }
        Post post = new Post(
                entity.id, entity.authorId, entity.category, entity.title, entity.body, entity.status,
                entity.createdAt, entity.updatedAt, entity.version
        );
        post.setMedia(entity.imageUrls, entity.videoUrl, entity.targetBand);
        post.setBackground(entity.background);
        return post;
    }
}
