package com.ieltspath.community.api.controller;

import org.springframework.security.access.prepost.PreAuthorize;

import com.ieltspath.commonsecurity.currentuser.CurrentUserProvider;
import com.ieltspath.commonsecurity.role.CanonicalRoles;
import com.ieltspath.community.api.dto.request.ModerationRequest;
import com.ieltspath.community.api.dto.request.ShareAchievementRequest;
import com.ieltspath.community.api.dto.response.PageResponse;
import com.ieltspath.community.api.dto.response.PostResponse;
import com.ieltspath.community.api.dto.response.CursorResponse;
import com.ieltspath.community.application.CommunityActor;
import com.ieltspath.community.application.command.*;
import com.ieltspath.community.application.query.PageQuery;
import com.ieltspath.community.application.usecase.*;
import com.ieltspath.community.domain.vo.ReactionType;
import com.ieltspath.community.domain.vo.Relationship;
import com.ieltspath.community.domain.vo.FeedScope;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.UUID;

/**
 * The community feed of verified share cards: share an achievement, read the feed, cheer a card, follow and block.
 * Routes of the retired free-posting community live in {@link RetiredCommunityController}.
 */
@RestController
@RequestMapping("/api/community")
@RequiredArgsConstructor
@PreAuthorize("hasAnyRole('CUSTOMER', 'ADMIN')")
public class CommunityController {
    private final CurrentUserProvider currentUserProvider;
    private final ShareAchievementUseCase shareAchievementUseCase;
    private final GetPostUseCase getPostUseCase;
    private final DeletePostUseCase deletePostUseCase;
    private final ModeratePostUseCase moderatePostUseCase;
    private final AddReactionUseCase addReactionUseCase;
    private final RemoveReactionUseCase removeReactionUseCase;
    private final CommunityQueriesUseCase queries;
    private final ManageSocialUseCase social;
    private final ManageBlocksUseCase blocks;

    /** 201 with a new card, or 200 with the card already shared for this achievement. */
    @PostMapping("/shares")
    public ResponseEntity<PostResponse> share(@Valid @RequestBody ShareAchievementRequest request) {
        var currentActor = actor();
        var outcome = shareAchievementUseCase.execute(currentActor,
                new ShareAchievementCommand(request.type(), request.code()));
        var body = PostResponse.from(queries.enrichPosts(currentActor, java.util.List.of(outcome.post())).getFirst());
        return ResponseEntity.status(outcome.created() ? HttpStatus.CREATED : HttpStatus.OK).body(body);
    }

    /**
     * The feed, newest first, by cursor. {@code pagination}, {@code page}, {@code category} and {@code q} are still
     * accepted from older clients and ignored: cards have no category and no text to search.
     */
    @GetMapping("/posts")
    public CursorResponse<PostResponse> list(
            @RequestParam(name = "size", defaultValue = "10") int size,
            @RequestParam(name = "cursor", required = false) String cursor,
            @RequestParam(name = "scope", defaultValue = "ALL") FeedScope scope
    ) {
        var result = queries.feed(actor(), null, false, scope == FeedScope.FOLLOWING, null, cursor, size);
        return new CursorResponse<>(result.content().stream().map(PostResponse::from).toList(),
                result.nextCursor(), result.hasNext(), result.size());
    }

    @GetMapping("/posts/{id:[a-fA-F0-9\\-]{36}}")
    public PostResponse get(@PathVariable("id") UUID id) {
        var currentActor = actor();
        var result = getPostUseCase.execute(id, currentActor);
        return PostResponse.from(queries.enrichPosts(currentActor, java.util.List.of(result)).getFirst());
    }

    @DeleteMapping("/posts/{id:[a-fA-F0-9\\-]{36}}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable("id") UUID id) {
        deletePostUseCase.execute(actor(), new DeletePostCommand(id));
    }

    @PutMapping("/posts/{id:[a-fA-F0-9\\-]{36}}/status")
    public PostResponse moderate(@PathVariable("id") UUID id, @Valid @RequestBody ModerationRequest request) {
        return PostResponse.from(moderatePostUseCase.execute(actor(), new ModeratePostCommand(id, request.status())));
    }

    @GetMapping("/users/{userId}/profile")
    public com.ieltspath.community.application.result.PublicProfile profile(@PathVariable("userId") UUID userId) {
        return queries.profile(actor(), userId);
    }

    @GetMapping("/users/{userId}/posts")
    public CursorResponse<PostResponse> userPosts(@PathVariable("userId") UUID userId,
            @RequestParam(name = "cursor", required = false) String cursor,
            @RequestParam(name = "size", defaultValue = "10") int size) {
        var currentActor = actor();
        queries.requireVisibleUser(currentActor, userId);
        var result = queries.feed(currentActor, userId, false, false, null, cursor, size);
        return new CursorResponse<>(result.content().stream().map(PostResponse::from).toList(),
                result.nextCursor(), result.hasNext(), result.size());
    }

    @PostMapping("/users/{userId}/follow")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void follow(@PathVariable("userId") UUID userId) { social.follow(actor(), userId); }

    @DeleteMapping("/users/{userId}/follow")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void unfollow(@PathVariable("userId") UUID userId) { social.unfollow(actor(), userId); }

    @GetMapping("/users/{userId}/followers")
    public CursorResponse<com.ieltspath.community.application.result.PublicProfile> followers(
            @PathVariable("userId") UUID userId,
            @RequestParam(name = "cursor", required = false) String cursor,
            @RequestParam(name = "size", defaultValue = "10") int size) {
        var currentActor = actor();
        queries.requireVisibleUser(currentActor, userId);
        var result = queries.follows(currentActor, userId, true, cursor, size);
        return new CursorResponse<>(result.content(), result.nextCursor(), result.hasNext(), result.size());
    }

    @GetMapping("/users/{userId}/following")
    public CursorResponse<com.ieltspath.community.application.result.PublicProfile> following(
            @PathVariable("userId") UUID userId,
            @RequestParam(name = "cursor", required = false) String cursor,
            @RequestParam(name = "size", defaultValue = "10") int size) {
        var currentActor = actor();
        queries.requireVisibleUser(currentActor, userId);
        var result = queries.follows(currentActor, userId, false, cursor, size);
        return new CursorResponse<>(result.content(), result.nextCursor(), result.hasNext(), result.size());
    }

    @PostMapping("/blocks/{userId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void block(@PathVariable("userId") UUID userId) {
        blocks.block(actor(), userId);
    }

    @DeleteMapping("/blocks/{userId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void unblock(@PathVariable("userId") UUID userId) {
        blocks.unblock(actor(), userId);
    }

    @GetMapping("/blocks")
    public PageResponse<com.ieltspath.community.application.result.PublicProfile> blockedUsers(
            @RequestParam(name = "page", defaultValue = "0") int page,
            @RequestParam(name = "size", defaultValue = "20") int size) {
        var result = blocks.listBlocked(actor(), new PageQuery(page, size));
        return new PageResponse<>(result.content(), result.page(), result.size(),
                result.totalElements(), result.totalPages(), "createdAt,desc;blockedId,desc");
    }

    @GetMapping("/users/{userId}/relationship")
    public Relationship relationship(@PathVariable("userId") UUID userId) {
        var currentActor = actor();
        queries.requireVisibleUser(currentActor, userId);
        return queries.relationship(currentActor, userId);
    }

    /** {@code type} is HEART, CONGRATS, CHEER or FIRE; a learner holds one reaction per card and may switch it. */
    @PutMapping("/posts/{postId}/reactions/{type}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void react(@PathVariable("postId") UUID postId, @PathVariable("type") ReactionType type) {
        addReactionUseCase.execute(actor(), new AddReactionCommand(postId, type));
    }

    @DeleteMapping("/posts/{postId}/reactions/{type}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void unreact(@PathVariable("postId") UUID postId, @PathVariable("type") ReactionType type) {
        removeReactionUseCase.execute(actor(), new RemoveReactionCommand(postId, type));
    }

    private CommunityActor actor() {
        var user = currentUserProvider.requireCurrentUser();
        return new CommunityActor(user.id(), user.hasRole(CanonicalRoles.ADMIN));
    }
}
