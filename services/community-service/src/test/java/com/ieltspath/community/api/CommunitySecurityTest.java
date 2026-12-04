package com.ieltspath.community.api;

import com.ieltspath.commonsecurity.currentuser.CurrentUser;
import com.ieltspath.commonsecurity.currentuser.CurrentUserProvider;
import com.ieltspath.commonsecurity.role.CanonicalRoles;
import com.ieltspath.community.api.controller.CommunityController;
import com.ieltspath.community.api.controller.RetiredCommunityController;
import com.ieltspath.community.application.CommunityActor;
import com.ieltspath.community.application.command.AddReactionCommand;
import com.ieltspath.community.application.command.ModeratePostCommand;
import com.ieltspath.community.application.command.ShareAchievementCommand;
import com.ieltspath.community.application.result.CursorResult;
import com.ieltspath.community.application.result.PostResult;
import com.ieltspath.community.application.usecase.*;
import com.ieltspath.community.domain.aggregate.Post;
import com.ieltspath.community.domain.exception.CommunityForbiddenException;
import com.ieltspath.community.domain.exception.CommunityUnavailableException;
import com.ieltspath.community.domain.vo.ContentStatus;
import com.ieltspath.community.domain.vo.PostCategory;
import com.ieltspath.community.domain.vo.ReactionType;
import com.ieltspath.community.domain.vo.ShareCard;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest({CommunityController.class, RetiredCommunityController.class})
@TestPropertySource(properties = {
        "spring.cloud.config.enabled=false",
        "app.auth.internal-jwt-issuer=urn:code-base:api-gateway",
        "app.auth.internal-jwt-secret=SGs1cjhXY1lBOEo4am8ycnVJQkNFWFJjSGhVZlNEVXFQMTZIMjlQMXN4bz0="
})
class CommunitySecurityTest {
    @Autowired MockMvc mvc;

    @MockitoBean CurrentUserProvider currentUserProvider;
    @MockitoBean ShareAchievementUseCase shareAchievementUseCase;
    @MockitoBean GetPostUseCase getPostUseCase;
    @MockitoBean DeletePostUseCase deletePostUseCase;
    @MockitoBean ModeratePostUseCase moderatePostUseCase;
    @MockitoBean AddReactionUseCase addReactionUseCase;
    @MockitoBean RemoveReactionUseCase removeReactionUseCase;
    @MockitoBean CommunityQueriesUseCase queries;
    @MockitoBean ManageSocialUseCase social;
    @MockitoBean ManageBlocksUseCase blocks;

    private static RequestPostProcessor learner(UUID id) {
        return jwt().jwt(token -> token.subject(id.toString()).claim("roles", List.of("CUSTOMER")));
    }

    private UUID signedInLearner() {
        UUID id = UUID.randomUUID();
        when(currentUserProvider.requireCurrentUser()).thenReturn(new CurrentUser(id, Set.of(CanonicalRoles.CUSTOMER)));
        return id;
    }

    private static PostResult card(UUID author) {
        return PostResult.from(Post.template(author,
                new ShareCard("BADGE", "STREAK_30", 30, Instant.parse("2026-11-30T08:00:00Z"))), Map.of());
    }

    @Test
    void rawIdentityHeadersDoNotAuthenticate() throws Exception {
        mvc.perform(get("/api/community/posts")
                        .header("X-User-Id", "00000000-0000-0000-0000-000000000001")
                        .header("X-User-Roles", "ADMIN"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void sharingAndTheFeedRequireAuthentication() throws Exception {
        mvc.perform(post("/api/community/shares").with(csrf()).contentType("application/json")
                .content("{\"type\":\"BADGE\",\"code\":\"STREAK_7\"}")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/community/posts?scope=FOLLOWING")).andExpect(status().isUnauthorized());
        verifyNoInteractions(shareAchievementUseCase, queries);
    }

    @Test
    void aNewShareAnswersCreatedWithTheCardForTheAuthenticatedLearner() throws Exception {
        UUID id = signedInLearner();
        var actor = new CommunityActor(id, false);
        var result = card(id);
        when(shareAchievementUseCase.execute(actor, new ShareAchievementCommand("BADGE", "STREAK_30")))
                .thenReturn(new ShareAchievementUseCase.Outcome(result, true));
        when(queries.enrichPosts(eq(actor), anyList())).thenReturn(List.of(result));

        mvc.perform(post("/api/community/shares").with(learner(id)).contentType("application/json")
                        .content("{\"type\":\"BADGE\",\"code\":\"STREAK_30\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.kind").value("TEMPLATE"))
                .andExpect(jsonPath("$.share.type").value("BADGE"))
                .andExpect(jsonPath("$.share.code").value("STREAK_30"))
                .andExpect(jsonPath("$.share.value").value(30))
                .andExpect(jsonPath("$.body").value(""));
    }

    @Test
    void sharingTheSameAchievementAgainAnswersOkWithTheExistingCard() throws Exception {
        UUID id = signedInLearner();
        var actor = new CommunityActor(id, false);
        var result = card(id);
        when(shareAchievementUseCase.execute(eq(actor), any())).thenReturn(new ShareAchievementUseCase.Outcome(result, false));
        when(queries.enrichPosts(eq(actor), anyList())).thenReturn(List.of(result));

        mvc.perform(post("/api/community/shares").with(learner(id)).contentType("application/json")
                        .content("{\"type\":\"BADGE\",\"code\":\"STREAK_30\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(result.id().toString()));
    }

    @Test
    void anAchievementNotEarnedIsForbiddenWithAStableCode() throws Exception {
        UUID id = signedInLearner();
        when(shareAchievementUseCase.execute(any(), any())).thenThrow(new CommunityForbiddenException(
                "Bạn chưa đạt thành tích này nên chưa thể chia sẻ.", "ACHIEVEMENT_NOT_EARNED"));

        mvc.perform(post("/api/community/shares").with(learner(id)).contentType("application/json")
                        .content("{\"type\":\"BADGE\",\"code\":\"STREAK_100\"}"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.message").value("Bạn chưa đạt thành tích này nên chưa thể chia sẻ."))
                .andExpect(jsonPath("$.details.code").value("ACHIEVEMENT_NOT_EARNED"));
    }

    @Test
    void learningDownAnswersServiceUnavailable() throws Exception {
        UUID id = signedInLearner();
        when(shareAchievementUseCase.execute(any(), any())).thenThrow(new CommunityUnavailableException(
                "Chưa chia sẻ được lúc này vì không kiểm tra được thành tích. Vui lòng thử lại sau."));

        mvc.perform(post("/api/community/shares").with(learner(id)).contentType("application/json")
                        .content("{\"type\":\"BADGE\",\"code\":\"STREAK_7\"}"))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.message").value("Chưa chia sẻ được lúc này vì không kiểm tra được thành tích. Vui lòng thử lại sau."));
    }

    @Test
    void aMalformedAchievementCodeIsRejectedBeforeAskingLearning() throws Exception {
        UUID id = signedInLearner();
        mvc.perform(post("/api/community/shares").with(learner(id)).contentType("application/json")
                        .content("{\"type\":\"BADGE\",\"code\":\"streak 7; drop\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.details.code").value("Mã thành tích không hợp lệ"));
        mvc.perform(post("/api/community/shares").with(learner(id)).contentType("application/json")
                        .content("{\"type\":\"BADGE\"}"))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(shareAchievementUseCase);
    }

    @Test
    void theFeedPassesScopeAndCursorAndIgnoresTheRetiredFilters() throws Exception {
        UUID id = signedInLearner();
        var actor = new CommunityActor(id, false);
        when(queries.feed(actor, null, false, true, null, "encoded-cursor", 10))
                .thenReturn(new CursorResult<>(List.of(card(UUID.randomUUID())), "next", true, 10));

        mvc.perform(get("/api/community/posts?pagination=cursor&scope=FOLLOWING&category=QUESTION&q=hello&cursor=encoded-cursor")
                        .with(learner(id)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].kind").value("TEMPLATE"))
                .andExpect(jsonPath("$.nextCursor").value("next"))
                .andExpect(jsonPath("$.hasNext").value(true));

        verify(queries).feed(actor, null, false, true, null, "encoded-cursor", 10);
    }

    @Test
    void anUnknownFeedScopeIsABadRequest() throws Exception {
        UUID id = signedInLearner();
        mvc.perform(get("/api/community/posts?scope=EVERYONE").with(learner(id))).andExpect(status().isBadRequest());
    }

    @Test
    void cheersForwardTheAuthenticatedActorAndUnknownTypesAreRejected() throws Exception {
        UUID id = signedInLearner();
        UUID postId = UUID.randomUUID();

        mvc.perform(put("/api/community/posts/{id}/reactions/CONGRATS", postId).with(learner(id)))
                .andExpect(status().isNoContent());
        verify(addReactionUseCase).execute(new CommunityActor(id, false), new AddReactionCommand(postId, ReactionType.CONGRATS));

        mvc.perform(put("/api/community/posts/{id}/reactions/ANGRY", postId).with(learner(id)))
                .andExpect(status().isBadRequest());
    }

    @Test
    void mapsVerifiedAdminRoleToAdministratorCapability() throws Exception {
        UUID adminId = UUID.randomUUID();
        UUID postId = UUID.randomUUID();
        Instant now = Instant.now();
        var result = new PostResult(postId, UUID.randomUUID(), PostCategory.GENERAL, null, "", ContentStatus.HIDDEN,
                Map.of(), now, now);
        when(currentUserProvider.requireCurrentUser()).thenReturn(new CurrentUser(adminId, Set.of(CanonicalRoles.ADMIN)));
        when(moderatePostUseCase.execute(eq(new CommunityActor(adminId, true)), any(ModeratePostCommand.class)))
                .thenReturn(result);

        mvc.perform(put("/api/community/posts/{id}/status", postId)
                        .with(jwt().jwt(token -> token.subject(adminId.toString()).claim("roles", List.of("ADMIN"))))
                        .contentType("application/json")
                        .content("{\"status\":\"HIDDEN\"}"))
                .andExpect(status().isOk());

        verify(moderatePostUseCase).execute(eq(new CommunityActor(adminId, true)), any(ModeratePostCommand.class));
    }

    @Test
    void retiredRoutesAnswerGoneWithAVietnameseMessage() throws Exception {
        UUID id = signedInLearner();
        UUID any = UUID.randomUUID();
        var calls = List.of(
                post("/api/community/posts").contentType("application/json").content("{\"category\":\"GENERAL\",\"body\":\"x\"}"),
                put("/api/community/posts/{id}", any).contentType("application/json").content("{}"),
                post("/api/community/media/images"),
                post("/api/community/posts/{id}/comments", any).contentType("application/json").content("{}"),
                get("/api/community/posts/{id}/comments", any),
                get("/api/community/comments/{id}/replies", any),
                put("/api/community/comments/{id}", any).contentType("application/json").content("{}"),
                delete("/api/community/comments/{id}", any),
                put("/api/community/comments/{id}/reactions/LIKE", any),
                get("/api/community/users/mention-suggestions?q=an"),
                post("/api/community/reports").contentType("application/json").content("{}"),
                get("/api/community/admin/reports"),
                put("/api/community/admin/reports/{id}/decision", any).contentType("application/json").content("{}"),
                get("/api/community/posts/bookmarked"),
                post("/api/community/posts/{id}/bookmark", any),
                delete("/api/community/posts/{id}/bookmark", any));
        for (var call : calls) {
            mvc.perform(call.with(learner(id)))
                    .andExpect(status().isGone())
                    .andExpect(jsonPath("$.message").value("Tính năng này đã ngừng. Bạn có thể chia sẻ thành tích học tập lên bảng tin."))
                    .andExpect(jsonPath("$.details.code").value("FEATURE_RETIRED"));
        }
    }

    @Test
    void retiredRoutesStillRequireAuthentication() throws Exception {
        mvc.perform(post("/api/community/posts").with(csrf()).contentType("application/json").content("{}"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void nonExistentPathReturnsNotFoundWithStandardErrorResponse() throws Exception {
        UUID id = UUID.randomUUID();
        mvc.perform(post("/api/community/posts/upload-image").with(learner(id)))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404))
                .andExpect(jsonPath("$.path").value("/api/community/posts/upload-image"));
    }

    @Test
    void malformedUuidPathVariableReturnsBadRequest() throws Exception {
        UUID id = signedInLearner();
        mvc.perform(put("/api/community/posts/not-a-uuid/reactions/HEART").with(learner(id)))
                .andExpect(status().isBadRequest());
    }

    @Test
    void publicProfileRequiresAuthentication() throws Exception {
        mvc.perform(get("/api/community/users/" + UUID.randomUUID() + "/profile")).andExpect(status().isUnauthorized());
    }

    @Test
    void publicProfileReturnsTheTargetBandAndStreakForTheViewer() throws Exception {
        UUID viewer = signedInLearner(), target = UUID.randomUUID();
        when(queries.profile(new CommunityActor(viewer, false), target)).thenReturn(
                new com.ieltspath.community.application.result.PublicProfile(target, "An", null, "Bio",
                        new java.math.BigDecimal("6.5"), 4));

        mvc.perform(get("/api/community/users/" + target + "/profile").with(learner(viewer)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(target.toString()))
                .andExpect(jsonPath("$.displayName").value("An"))
                .andExpect(jsonPath("$.targetBand").value(6.5))
                .andExpect(jsonPath("$.streak").value(4));
    }
}
