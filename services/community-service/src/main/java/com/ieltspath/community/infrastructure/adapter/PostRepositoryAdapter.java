package com.ieltspath.community.infrastructure.adapter;

import com.ieltspath.community.domain.aggregate.Post;
import com.ieltspath.community.domain.repository.PostRepository;
import com.ieltspath.community.domain.vo.CommunityPage;
import com.ieltspath.community.domain.vo.ContentStatus;
import com.ieltspath.community.domain.vo.PostCategory;
import com.ieltspath.community.domain.vo.PostKind;
import com.ieltspath.community.infrastructure.persistence.mapper.PostPersistenceMapper;
import com.ieltspath.community.infrastructure.persistence.repository.PostJpaRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Repository;

import java.util.Optional;
import java.util.UUID;

@Repository
@RequiredArgsConstructor
public class PostRepositoryAdapter implements PostRepository {
    private final PostJpaRepository repository;
    private final PostPersistenceMapper mapper;

    @Override
    public Post save(Post post) {
        return mapper.toDomain(repository.save(mapper.toEntity(post)));
    }

    @Override
    public Optional<Post> findById(UUID id) {
        return repository.findById(id).map(mapper::toDomain);
    }

    @Override
    public Optional<Post> findTemplate(UUID authorId, String shareType, String shareCode) {
        return repository.findFirstByAuthorIdAndKindAndShareTypeAndShareCodeAndStatusNot(
                authorId, PostKind.TEMPLATE, shareType, shareCode, ContentStatus.DELETED).map(mapper::toDomain);
    }

    @Override
    public CommunityPage<Post> findByStatus(ContentStatus status, int page, int size) {
        var sort = Sort.by(Sort.Direction.DESC, "createdAt").and(Sort.by(Sort.Direction.DESC, "id"));
        var result = repository.findByStatus(status, PageRequest.of(page, size, sort));
        return new CommunityPage<>(result.getContent().stream().map(mapper::toDomain).toList(), result.getTotalElements());
    }

    @Override
    public CommunityPage<Post> findByStatusAndCategory(ContentStatus status, PostCategory category, int page, int size) {
        var sort = Sort.by(Sort.Direction.DESC, "createdAt").and(Sort.by(Sort.Direction.DESC, "id"));
        var result = repository.findByStatusAndCategory(status, category, PageRequest.of(page, size, sort));
        return new CommunityPage<>(result.getContent().stream().map(mapper::toDomain).toList(), result.getTotalElements());
    }

    @Override
    public CommunityPage<Post> findByStatusVisibleTo(ContentStatus status, UUID viewerId, int page, int size) {
        var sort = Sort.by(Sort.Direction.DESC, "created_at").and(Sort.by(Sort.Direction.DESC, "id"));
        var result = repository.findByStatusVisibleTo(status.name(), viewerId, PageRequest.of(page, size, sort));
        return new CommunityPage<>(result.getContent().stream().map(mapper::toDomain).toList(), result.getTotalElements());
    }

    @Override
    public CommunityPage<Post> findByStatusAndCategoryVisibleTo(ContentStatus status, PostCategory category, UUID viewerId, int page, int size) {
        var sort = Sort.by(Sort.Direction.DESC, "created_at").and(Sort.by(Sort.Direction.DESC, "id"));
        var result = repository.findByStatusAndCategoryVisibleTo(status.name(), category.name(), viewerId, PageRequest.of(page, size, sort));
        return new CommunityPage<>(result.getContent().stream().map(mapper::toDomain).toList(), result.getTotalElements());
    }
}
