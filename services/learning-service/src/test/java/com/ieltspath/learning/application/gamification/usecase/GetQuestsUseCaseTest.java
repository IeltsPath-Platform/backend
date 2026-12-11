package com.ieltspath.learning.application.gamification.usecase;

import com.ieltspath.learning.application.gamification.service.BadgeService;
import com.ieltspath.learning.application.gamification.service.GamificationRecorder;
import com.ieltspath.learning.application.gamification.service.QuestService;
import com.ieltspath.learning.application.mastery.service.KnowledgePointDirectory;
import com.ieltspath.learning.application.shared.port.CurriculumContent;
import com.ieltspath.learning.application.shared.port.LearnerLock;
import com.ieltspath.learning.application.shared.port.LearningContentClient;
import com.ieltspath.learning.application.shared.port.TopicCatalog;
import com.ieltspath.learning.application.study.service.LearnerTimezones;
import com.ieltspath.learning.domain.gamification.repository.QuestRepository;
import com.ieltspath.learning.domain.mastery.aggregate.MasteryProfile;
import com.ieltspath.learning.domain.mastery.repository.KnowledgePointCatalogRepository;
import com.ieltspath.learning.domain.mastery.repository.MasteryProfileRepository;
import com.ieltspath.learning.domain.mastery.vo.KnowledgePointCatalogEntry;
import com.ieltspath.learning.domain.mastery.vo.MasteryTier;
import com.ieltspath.learning.domain.mastery.vo.QuestionAttemptEvent;
import com.ieltspath.learning.domain.mastery.vo.QuestionEventSource;
import com.ieltspath.learning.domain.review.repository.ReviewItemRepository;
import org.junit.jupiter.api.Test;
import org.springframework.transaction.support.SimpleTransactionStatus;
import org.springframework.transaction.support.TransactionCallback;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class GetQuestsUseCaseTest {
    private final LearnerLock lock = mock(LearnerLock.class);
    private final QuestRepository questRepository = mock(QuestRepository.class);
    private final MasteryProfileRepository profiles = mock(MasteryProfileRepository.class);
    private final ReviewItemRepository reviews = mock(ReviewItemRepository.class);
    private final KnowledgePointCatalogRepository catalog = mock(KnowledgePointCatalogRepository.class);
    private final GamificationRecorder gamification = mock(GamificationRecorder.class);
    private final LearnerTimezones timezones = mock(LearnerTimezones.class);
    private final BadgeService badges = mock(BadgeService.class);
    private final CurriculumContent curriculumContent = mock(CurriculumContent.class);

    private final TransactionTemplate transactions = new TransactionTemplate() {
        @Override
        public <T> T execute(TransactionCallback<T> action) {
            boolean previous = TransactionSynchronizationManager.isActualTransactionActive();
            TransactionSynchronizationManager.setActualTransactionActive(true);
            try {
                return action.doInTransaction(new SimpleTransactionStatus());
            } finally {
                TransactionSynchronizationManager.setActualTransactionActive(previous);
            }
        }
    };

    private QuestService questService() {
        return new QuestService(questRepository, profiles, reviews, catalog, gamification, timezones, badges,
                5, 20, 3, 30, 10, 30, 10);
    }

    @Test
    void viewReadsTopicCatalogAndDirectoryOutsideTransaction() {
        UUID userId = UUID.randomUUID();
        UUID weakPoint = UUID.randomUUID();
        when(timezones.zoneOf(userId)).thenReturn(ZoneId.of("Asia/Ho_Chi_Minh"));
        when(reviews.findPending(userId)).thenReturn(List.of());
        when(profiles.findAll(userId)).thenReturn(List.of(
                new MasteryProfile(userId, weakPoint, 0.3, MasteryTier.PRIORITY, 5, 0, Instant.now(), null, null, List.of())));

        List<QuestRepository.Quest> stored = new ArrayList<>();
        when(questRepository.find(eq(userId), any(LocalDate.class))).thenAnswer(inv -> List.copyOf(stored));
        doAnswer(inv -> {
            LocalDate day = inv.getArgument(1);
            List<QuestRepository.NewQuest> items = inv.getArgument(2);
            for (QuestRepository.NewQuest item : items) {
                stored.add(new QuestRepository.Quest(UUID.randomUUID(), userId, day, item.type(),
                        item.targetKnowledgePointId(), item.required(), 0, null, item.xpReward(), item.pointsReward()));
            }
            return null;
        }).when(questRepository).insertIfAbsent(eq(userId), any(LocalDate.class), any());

        LearningContentClient.KnowledgePoint kp = new LearningContentClient.KnowledgePoint(
                weakPoint, "R60_TFNG", "True False Not Given", "STRATEGY", "READING", null, true);
        List<LearningContentClient.Topic> topics = List.of(new LearningContentClient.Topic(
                UUID.randomUUID(), "T1", "Topic 1", 1, null, List.of(kp), null, false, null, null, null));

        TopicCatalog guardedCatalog = includeErrorTraps -> {
            if (TransactionSynchronizationManager.isActualTransactionActive()) {
                throw new AssertionError("Remote call inside a transaction: CurriculumContent#getTopicSequence");
            }
            return topics;
        };
        KnowledgePointDirectory directory = new KnowledgePointDirectory(curriculumContent, guardedCatalog);
        GetQuestsUseCase useCase = new GetQuestsUseCase(lock, questService(), directory, guardedCatalog, transactions);

        GetQuestsUseCase.QuestsView view = useCase.view(userId);

        assertEquals(List.of("PRACTICE", "WEAKNESS", "STREAK"),
                view.quests().stream().map(GetQuestsUseCase.Item::type).toList());
        assertNotNull(view.quests().get(1).target());
        assertEquals("R60_TFNG", view.quests().get(1).target().code());
        assertEquals("True False Not Given", view.quests().get(1).target().name());
    }

    @Test
    void viewFallsBackToLongerPracticeWhenTopicCatalogIsUnavailableOutsideTransaction() {
        UUID userId = UUID.randomUUID();
        when(timezones.zoneOf(userId)).thenReturn(ZoneId.of("Asia/Ho_Chi_Minh"));

        List<QuestRepository.Quest> stored = new ArrayList<>();
        when(questRepository.find(eq(userId), any(LocalDate.class))).thenAnswer(inv -> List.copyOf(stored));
        doAnswer(inv -> {
            LocalDate day = inv.getArgument(1);
            List<QuestRepository.NewQuest> items = inv.getArgument(2);
            for (QuestRepository.NewQuest item : items) {
                stored.add(new QuestRepository.Quest(UUID.randomUUID(), userId, day, item.type(),
                        item.targetKnowledgePointId(), item.required(), 0, null, item.xpReward(), item.pointsReward()));
            }
            return null;
        }).when(questRepository).insertIfAbsent(eq(userId), any(LocalDate.class), any());

        TopicCatalog failingCatalog = includeErrorTraps -> {
            if (TransactionSynchronizationManager.isActualTransactionActive()) {
                throw new AssertionError("Remote call inside a transaction: CurriculumContent#getTopicSequence");
            }
            throw new IllegalStateException("content unavailable");
        };
        KnowledgePointDirectory directory = new KnowledgePointDirectory(curriculumContent, failingCatalog);
        GetQuestsUseCase useCase = new GetQuestsUseCase(lock, questService(), directory, failingCatalog, transactions);

        GetQuestsUseCase.QuestsView view = useCase.view(userId);

        assertEquals(List.of("PRACTICE", "PRACTICE_PLUS", "STREAK"),
                view.quests().stream().map(GetQuestsUseCase.Item::type).toList());
    }

    @Test
    void recordCreatesDailyQuestsFromLocalCatalogWithoutRemoteCallsInsideTransaction() {
        UUID userId = UUID.randomUUID();
        UUID weakPoint = UUID.randomUUID();
        when(timezones.zoneOf(userId)).thenReturn(ZoneId.of("Asia/Ho_Chi_Minh"));
        when(reviews.findPending(userId)).thenReturn(List.of());
        when(profiles.findAll(userId)).thenReturn(List.of(
                new MasteryProfile(userId, weakPoint, 0.3, MasteryTier.PRIORITY, 5, 0, Instant.now(), null, null, List.of())));
        when(catalog.findAll()).thenReturn(List.of(
                new KnowledgePointCatalogEntry(weakPoint, UUID.randomUUID(), true)));

        List<QuestRepository.Quest> stored = new ArrayList<>();
        when(questRepository.find(eq(userId), any(LocalDate.class))).thenAnswer(inv -> List.copyOf(stored));
        doAnswer(inv -> {
            LocalDate day = inv.getArgument(1);
            List<QuestRepository.NewQuest> items = inv.getArgument(2);
            for (QuestRepository.NewQuest item : items) {
                stored.add(new QuestRepository.Quest(UUID.randomUUID(), userId, day, item.type(),
                        item.targetKnowledgePointId(), item.required(), 0, null, item.xpReward(), item.pointsReward()));
            }
            return null;
        }).when(questRepository).insertIfAbsent(eq(userId), any(LocalDate.class), any());

        QuestService service = questService();
        List<QuestionAttemptEvent> events = List.of(QuestionAttemptEvent.of(
                userId, UUID.randomUUID(), List.of(weakPoint), true, 1000L, null,
                QuestionEventSource.FREE_PRACTICE, UUID.randomUUID(), true));

        transactions.execute(status -> {
            service.record(userId, events);
            return null;
        });

        assertEquals(List.of("PRACTICE", "WEAKNESS", "STREAK"),
                stored.stream().map(QuestRepository.Quest::type).toList());
        assertEquals(weakPoint, stored.get(1).targetKnowledgePointId());
    }
}
