package com.ieltspath.community.application.usecase;

import com.ieltspath.community.application.CommunityActor;
import com.ieltspath.community.application.command.ShareAchievementCommand;
import com.ieltspath.community.application.port.ShareableLookup;
import com.ieltspath.community.application.result.PostResult;
import com.ieltspath.community.domain.aggregate.Post;
import com.ieltspath.community.domain.exception.CommunityForbiddenException;
import com.ieltspath.community.domain.repository.PostRepository;
import com.ieltspath.community.domain.vo.ShareCard;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.Map;

/**
 * Posts a share card for an achievement Learning confirms the learner has. Learning is asked first, outside any
 * transaction; the card is then written in a short transaction. Sharing the same achievement again returns the card
 * already there, so a learner cannot flood the feed.
 */
@Service
public class ShareAchievementUseCase {
    /** Whether the card was written by this call or was already there. */
    public record Outcome(PostResult post, boolean created) {}

    private final ShareableLookup shareables;
    private final PostRepository posts;
    private final TransactionTemplate transactions;

    public ShareAchievementUseCase(ShareableLookup shareables, PostRepository posts, TransactionTemplate transactions) {
        this.shareables = shareables;
        this.posts = posts;
        this.transactions = transactions;
    }

    public Outcome execute(CommunityActor actor, ShareAchievementCommand command) {
        ShareCard card = shareables.shareables(actor.userId()).stream()
                .filter(item -> item.type().equals(command.type()) && item.code().equals(command.code()))
                .findFirst()
                .orElseThrow(() -> new CommunityForbiddenException("Bạn chưa đạt thành tích này nên chưa thể chia sẻ.",
                        "ACHIEVEMENT_NOT_EARNED"));
        try {
            return transactions.execute(status -> posts.findTemplate(actor.userId(), card.type(), card.code())
                    .map(existing -> new Outcome(PostResult.from(existing, Map.of()), false))
                    .orElseGet(() -> new Outcome(PostResult.from(posts.save(Post.template(actor.userId(), card)), Map.of()), true)));
        } catch (DataIntegrityViolationException concurrentShare) {
            // A parallel request for the same achievement won the unique index; answer with its card.
            return transactions.execute(status -> posts.findTemplate(actor.userId(), card.type(), card.code())
                    .map(existing -> new Outcome(PostResult.from(existing, Map.of()), false))
                    .orElseThrow(() -> concurrentShare));
        }
    }
}
