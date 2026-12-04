package com.ieltspath.community.infrastructure;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.ieltspath.community.domain.vo.FeedCursor;
import com.ieltspath.community.domain.vo.PostCategory;
import com.ieltspath.community.domain.vo.PostKind;
import com.ieltspath.community.domain.vo.ReactionType;
import com.ieltspath.community.infrastructure.adapter.CommunityReadRepositoryAdapter;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

@Testcontainers(disabledWithoutDocker = true)
class CommunityReadRepositoryIntegrationTest {
    @Container
    static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:15-alpine");

    static JdbcTemplate jdbc;
    static CommunityReadRepositoryAdapter reads;
    static final UUID VIEWER = UUID.fromString("10000000-0000-4000-8000-000000000001");
    static final UUID AUTHOR = UUID.fromString("10000000-0000-4000-8000-000000000002");
    static final UUID OLDEST = UUID.fromString("10000000-0000-4000-8000-000000000003");
    static final UUID MIDDLE = UUID.fromString("10000000-0000-4000-8000-000000000004");
    static final UUID NEWEST = UUID.fromString("10000000-0000-4000-8000-000000000005");
    static final UUID UNFOLLOWED_AUTHOR = UUID.fromString("10000000-0000-4000-8000-000000000006");
    static final UUID UNFOLLOWED_CARD = UUID.fromString("10000000-0000-4000-8000-000000000007");
    static final UUID FREE_POST = UUID.fromString("10000000-0000-4000-8000-000000000008");
    static final UUID BLOCKED_REACTOR = UUID.fromString("10000000-0000-4000-8000-000000000009");
    static final Instant CREATED = Instant.parse("2026-10-16T10:00:00Z");

    @BeforeAll
    static void prepareDatabase() {
        Flyway.configure().dataSource(POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword()).load().migrate();
        var source = new DriverManagerDataSource(POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword());
        jdbc = new JdbcTemplate(source);
        reads = new CommunityReadRepositoryAdapter(new NamedParameterJdbcTemplate(jdbc), new ObjectMapper());
        insertCard(OLDEST, AUTHOR, "STREAK_7", 7);
        insertCard(MIDDLE, AUTHOR, "STREAK_30", 30);
        insertCard(NEWEST, AUTHOR, "COURSE_PASSED", null);
        insertCard(UNFOLLOWED_CARD, UNFOLLOWED_AUTHOR, "STREAK_7", 7);
        // A free post written before share cards: kept in the table, never shown in a feed.
        jdbc.update("INSERT INTO posts(id,author_id,category,body,status,created_at,updated_at) "
                + "VALUES (?,?,'GENERAL','old text','ACTIVE',?,?)", FREE_POST, AUTHOR,
                Timestamp.from(CREATED.plusSeconds(60)), Timestamp.from(CREATED.plusSeconds(60)));
        jdbc.update("INSERT INTO user_follows(follower_id,followee_id,created_at) VALUES (?,?,?)",
                VIEWER, AUTHOR, Timestamp.from(CREATED));
        // Five people cheer MIDDLE, one second apart; the viewer is the oldest; one reactor is blocked by the viewer.
        react(MIDDLE, VIEWER, "HEART", 0);
        for (int i = 1; i <= 3; i++) react(MIDDLE, UUID.randomUUID(), i == 1 ? "CONGRATS" : "HEART", i);
        react(MIDDLE, BLOCKED_REACTOR, "FIRE", 10);
        jdbc.update("INSERT INTO user_blocks(blocker_id,blocked_id,created_at) VALUES (?,?,now())", VIEWER, BLOCKED_REACTOR);
    }

    private static void insertCard(UUID id, UUID author, String code, Integer value) {
        jdbc.update("INSERT INTO posts(id,author_id,category,body,status,created_at,updated_at,kind,share_type,share_code,share_value,achieved_at) "
                        + "VALUES (?,?,'GENERAL','','ACTIVE',?,?,'TEMPLATE','BADGE',?,?,?)", id, author,
                Timestamp.from(CREATED), Timestamp.from(CREATED), code, value, Timestamp.from(CREATED.minusSeconds(3600)));
    }

    private static void react(UUID post, UUID user, String type, int secondsAfter) {
        jdbc.update("INSERT INTO post_reactions(post_id,user_id,reaction_type,created_at) VALUES (?,?,?,?)",
                post, user, type, Timestamp.from(CREATED.plusSeconds(secondsAfter)));
    }

    @Test
    void theFeedShowsOnlyShareCardsAndUsesIdToBreakTimestampTies() {
        var first = reads.feed(VIEWER, AUTHOR, false, false, null, null, 2);
        assertEquals(List.of(NEWEST, MIDDLE), first.stream().map(post -> post.getId()).toList());
        assertEquals(PostKind.TEMPLATE, first.getFirst().getKind());
        assertNull(first.getFirst().getShare().value());
        assertEquals(30, first.get(1).getShare().value());
        assertEquals("STREAK_30", first.get(1).getShare().code());

        var next = reads.feed(VIEWER, AUTHOR, false, false, null, new FeedCursor(CREATED, MIDDLE), 2);
        assertEquals(List.of(OLDEST), next.stream().map(post -> post.getId()).toList());
    }

    @Test
    void theFollowingFeedFiltersBeforeApplyingTheCursor() {
        var following = reads.feed(VIEWER, null, false, true, null, null, 10);
        assertEquals(List.of(NEWEST, MIDDLE, OLDEST), following.stream().map(post -> post.getId()).toList());
        // Other tests in this class add cards of their own, so check membership rather than the whole page.
        var everyone = reads.feed(VIEWER, null, false, false, null, null, 20).stream().map(post -> post.getId()).toList();
        assertEquals(true, everyone.containsAll(List.of(NEWEST, MIDDLE, OLDEST, UNFOLLOWED_CARD)));
        assertEquals(false, everyone.contains(FREE_POST));
        assertEquals(List.of(), reads.feed(UUID.randomUUID(), null, false, true, PostCategory.GENERAL, null, 10));
    }

    @Test
    void interactionsCountCheersAndListTheLatestVisibleReactorsNewestFirst() {
        var summary = reads.interactions(Set.of(MIDDLE, NEWEST), VIEWER);

        var middle = summary.get(MIDDLE);
        assertEquals(3L, middle.reactionCounts().get(ReactionType.HEART));
        assertEquals(1L, middle.reactionCounts().get(ReactionType.CONGRATS));
        assertEquals(1L, middle.reactionCounts().get(ReactionType.FIRE));
        assertEquals(0L, middle.reactionCounts().get(ReactionType.CHEER));
        assertEquals(ReactionType.HEART, middle.myReaction());
        assertEquals(true, middle.followingAuthor());
        assertEquals(3, middle.recentReactorIds().size());
        assertEquals(false, middle.recentReactorIds().contains(BLOCKED_REACTOR));
        assertEquals(false, middle.recentReactorIds().contains(VIEWER), "the viewer reacted first, so is not among the latest three");

        var newest = summary.get(NEWEST);
        assertEquals(0L, newest.reactionCounts().get(ReactionType.HEART));
        assertNull(newest.myReaction());
        assertEquals(List.of(), newest.recentReactorIds());
    }

    @Test
    void oneLearnerCannotHoldTwoCardsForTheSameAchievementUntilTheFirstIsDeleted() {
        UUID duplicate = UUID.randomUUID();
        assertThrows(org.springframework.dao.DataIntegrityViolationException.class,
                () -> insertCard(duplicate, AUTHOR, "STREAK_7", 7));
        UUID learner = UUID.randomUUID(), first = UUID.randomUUID(), second = UUID.randomUUID();
        insertCard(first, learner, "LEVEL_10", 10);
        jdbc.update("UPDATE posts SET status='DELETED' WHERE id=?", first);
        insertCard(second, learner, "LEVEL_10", 10);
    }

    @Test
    void aCardMustCarryItsAchievementAndAFreePostMustNot() {
        assertThrows(org.springframework.dao.DataIntegrityViolationException.class, () -> jdbc.update(
                "INSERT INTO posts(id,author_id,category,body,status,created_at,updated_at,kind) "
                        + "VALUES (?,?,'GENERAL','','ACTIVE',now(),now(),'TEMPLATE')", UUID.randomUUID(), AUTHOR));
        assertThrows(org.springframework.dao.DataIntegrityViolationException.class, () -> jdbc.update(
                "INSERT INTO posts(id,author_id,category,body,status,created_at,updated_at,share_code) "
                        + "VALUES (?,?,'GENERAL','x','ACTIVE',now(),now(),'STREAK_7')", UUID.randomUUID(), AUTHOR));
    }
}
