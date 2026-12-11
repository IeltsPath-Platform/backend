package com.ieltspath.learning.application.gamification.usecase;

import com.ieltspath.learning.application.gamification.service.QuestService;
import com.ieltspath.learning.application.mastery.service.KnowledgePointDirectory;
import com.ieltspath.learning.application.shared.port.LearnerLock;
import com.ieltspath.learning.application.shared.port.LearningContentClient;
import com.ieltspath.learning.application.shared.port.TopicCatalog;
import com.ieltspath.learning.application.shared.service.RemoteReads;
import com.ieltspath.learning.domain.gamification.repository.QuestRepository.Quest;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/** Today's quests of the learner, made on first read of the day. */
@Service
public class GetQuestsUseCase {
    private static final Logger log = LoggerFactory.getLogger(GetQuestsUseCase.class);

    public record Target(UUID knowledgePointId, String code, String name) {}

    public record Item(String type, int required, int progress, boolean completed, int xpReward, int pointsReward,
                       Target target) {}

    public record QuestsView(LocalDate date, int completed, List<Item> quests) {}

    private record Loaded(LocalDate date, List<Quest> quests) {}

    private final LearnerLock lock;
    private final QuestService quests;
    private final KnowledgePointDirectory directory;
    private final TopicCatalog topicCatalog;
    private final TransactionTemplate transactions;

    public GetQuestsUseCase(LearnerLock lock, QuestService quests, KnowledgePointDirectory directory,
                            TopicCatalog topicCatalog, TransactionTemplate transactions) {
        this.lock = lock;
        this.quests = quests;
        this.directory = directory;
        this.topicCatalog = topicCatalog;
        this.transactions = transactions;
    }

    public QuestsView view(UUID userId) {
        Loaded loaded = RemoteReads.run(transactions, reads -> {
            lock.lock(userId);
            LocalDate today = quests.today(userId);
            List<Quest> todays = quests.ensureToday(userId, today,
                    () -> reads.get(RemoteReads.key("topics"), () -> loadTopics(userId)));
            return new Loaded(today, todays);
        });
        boolean hasTarget = loaded.quests().stream().anyMatch(quest -> quest.targetKnowledgePointId() != null);
        // The directory is one call to Content, asked outside the transaction and only when a quest names a point.
        Map<UUID, KnowledgePointDirectory.Entry> described = hasTarget ? directory.describeForDisplay() : Map.of();
        List<Item> items = loaded.quests().stream().map(quest -> new Item(quest.type(), quest.required(), quest.progress(),
                quest.completed(), quest.xpReward(), quest.pointsReward(), target(quest, described))).toList();
        return new QuestsView(loaded.date(), (int) items.stream().filter(Item::completed).count(), items);
    }

    private Optional<List<LearningContentClient.Topic>> loadTopics(UUID userId) {
        try {
            return Optional.ofNullable(topicCatalog.topics(false));
        } catch (RuntimeException failure) {
            log.warn("Quest target unavailable, using the longer practice quest: userId={}, errorType={}", userId,
                    failure.getClass().getSimpleName());
            return Optional.empty();
        }
    }

    private static Target target(Quest quest, Map<UUID, KnowledgePointDirectory.Entry> described) {
        if (quest.targetKnowledgePointId() == null) return null;
        KnowledgePointDirectory.Entry meta = described.getOrDefault(quest.targetKnowledgePointId(),
                KnowledgePointDirectory.Entry.UNKNOWN);
        return new Target(quest.targetKnowledgePointId(), meta.code(), meta.name());
    }
}
