package com.ieltspath.community.domain.vo;
/**
 * HEART and the three cheers are what learners can give a share card. LIKE, LOVE, HELPFUL and ACCURATE belong to the
 * retired free posts and comments; they stay so stored reactions still read, but no new one is accepted on a card.
 */
public enum ReactionType {
    LIKE, LOVE, HELPFUL, ACCURATE, HEART, CONGRATS, CHEER, FIRE;

    /** Whether a learner may give this reaction to a share card. */
    public boolean cheer() {
        return this == HEART || this == CONGRATS || this == CHEER || this == FIRE;
    }
}
