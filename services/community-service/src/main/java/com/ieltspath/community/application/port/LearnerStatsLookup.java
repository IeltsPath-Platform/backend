package com.ieltspath.community.application.port;

import java.math.BigDecimal;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/** What the Learning Service shows beside a learner's public profile: the current streak and target band. */
public interface LearnerStatsLookup {
    /**
     * The stats of each listed learner Learning knows something about; the others are absent. Throws
     * {@link com.ieltspath.community.domain.exception.CommunityUnavailableException} when Learning cannot answer.
     */
    Map<UUID, LearnerStats> stats(Set<UUID> userIds);

    /**
     * {@code streakDays} is 0 for a learner with no streak; {@code targetBand} is {@code null} for a learner without
     * an active goal.
     */
    record LearnerStats(int streakDays, BigDecimal targetBand) {
        public static final LearnerStats NONE = new LearnerStats(0, null);
    }
}
