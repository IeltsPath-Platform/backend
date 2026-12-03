package com.ieltspath.community.application.usecase;

import com.ieltspath.community.application.CommunityActor;
import com.ieltspath.community.application.command.ShareAchievementCommand;
import com.ieltspath.community.application.port.ShareableLookup;
import com.ieltspath.community.domain.aggregate.Post;
import com.ieltspath.community.domain.exception.CommunityForbiddenException;
import com.ieltspath.community.domain.exception.CommunityUnavailableException;
import com.ieltspath.community.domain.repository.PostRepository;
import com.ieltspath.community.domain.vo.PostKind;
import com.ieltspath.community.domain.vo.ShareCard;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.transaction.support.TransactionCallback;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class ShareAchievementUseCaseTest {
    private final ShareableLookup shareables = mock(ShareableLookup.class);
    private final PostRepository posts = mock(PostRepository.class);
    private final TransactionTemplate transactions = immediateTransactions();
    private final ShareAchievementUseCase useCase = new ShareAchievementUseCase(shareables, posts, transactions);
    private final UUID learner = UUID.randomUUID();
    private final CommunityActor actor = new CommunityActor(learner, false);
    private final ShareCard streak = new ShareCard("BADGE", "STREAK_30", 30, Instant.parse("2026-11-30T08:00:00Z"));

    @SuppressWarnings("unchecked")
    private static TransactionTemplate immediateTransactions() {
        TransactionTemplate template = mock(TransactionTemplate.class);
        when(template.execute(any())).thenAnswer(call -> ((TransactionCallback<Object>) call.getArgument(0)).doInTransaction(null));
        return template;
    }

    @Test
    void anEarnedAchievementBecomesACardWithLearningsNumbers() {
        when(shareables.shareables(learner)).thenReturn(List.of(streak));
        when(posts.findTemplate(learner, "BADGE", "STREAK_30")).thenReturn(Optional.empty());
        when(posts.save(any())).thenAnswer(call -> call.getArgument(0));

        var outcome = useCase.execute(actor, new ShareAchievementCommand("BADGE", "STREAK_30"));

        assertTrue(outcome.created());
        var saved = ArgumentCaptor.forClass(Post.class);
        verify(posts).save(saved.capture());
        assertEquals(PostKind.TEMPLATE, saved.getValue().getKind());
        assertEquals(streak, saved.getValue().getShare());
        assertEquals("", saved.getValue().getBody());
        assertEquals(learner, saved.getValue().getAuthorId());
    }

    @Test
    void sharingAgainReturnsTheExistingCardWithoutWriting() {
        Post existing = Post.template(learner, streak);
        when(shareables.shareables(learner)).thenReturn(List.of(streak));
        when(posts.findTemplate(learner, "BADGE", "STREAK_30")).thenReturn(Optional.of(existing));

        var outcome = useCase.execute(actor, new ShareAchievementCommand("BADGE", "STREAK_30"));

        assertFalse(outcome.created());
        assertEquals(existing.getId(), outcome.post().id());
        verify(posts, never()).save(any());
    }

    @Test
    void anAchievementLearningDoesNotListIsForbidden() {
        when(shareables.shareables(learner)).thenReturn(List.of(streak));

        var error = assertThrows(CommunityForbiddenException.class,
                () -> useCase.execute(actor, new ShareAchievementCommand("BADGE", "STREAK_100")));

        assertEquals("ACHIEVEMENT_NOT_EARNED", error.getCode());
        assertEquals("Bạn chưa đạt thành tích này nên chưa thể chia sẻ.", error.getMessage());
        verifyNoInteractions(posts);
    }

    @Test
    void learningDownWritesNothing() {
        when(shareables.shareables(learner)).thenThrow(new CommunityUnavailableException("Vui lòng thử lại sau."));

        assertThrows(CommunityUnavailableException.class,
                () -> useCase.execute(actor, new ShareAchievementCommand("BADGE", "STREAK_30")));

        verifyNoInteractions(posts);
    }

    @Test
    void aParallelShareThatWinsTheUniqueIndexIsAnsweredWithItsCard() {
        Post winner = Post.template(learner, streak);
        when(shareables.shareables(learner)).thenReturn(List.of(streak));
        when(posts.findTemplate(learner, "BADGE", "STREAK_30")).thenReturn(Optional.empty(), Optional.of(winner));
        when(posts.save(any())).thenThrow(new DataIntegrityViolationException("uq_posts_author_share"));

        var outcome = useCase.execute(actor, new ShareAchievementCommand("BADGE", "STREAK_30"));

        assertFalse(outcome.created());
        assertEquals(winner.getId(), outcome.post().id());
    }
}
