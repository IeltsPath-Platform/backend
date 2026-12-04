package com.ieltspath.community.application.port;

import com.ieltspath.community.domain.vo.ShareCard;

import java.util.List;
import java.util.UUID;

/** The achievements Learning says a learner has earned and may share to the feed. */
public interface ShareableLookup {
    /**
     * Every achievement the learner may share now. Throws
     * {@link com.ieltspath.community.domain.exception.CommunityUnavailableException} when Learning cannot answer.
     */
    List<ShareCard> shareables(UUID userId);
}
