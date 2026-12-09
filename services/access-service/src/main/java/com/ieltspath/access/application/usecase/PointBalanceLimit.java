package com.ieltspath.access.application.usecase;

import com.ieltspath.access.domain.aggregate.PointWallet;
import com.ieltspath.access.domain.exception.PointBalanceLimitException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * The most points one wallet may hold. It stops points being added by a key, a learning reward or a manual adjustment.
 * Refunds ignore it, because they give back points the learner already had, and a wallet above it keeps its balance.
 */
@Component
public class PointBalanceLimit {

    private final long max;

    public PointBalanceLimit(@Value("${access.points.max-balance:1000}") long max) {
        if (max <= 0) throw new IllegalArgumentException("Maximum point balance must be greater than 0");
        this.max = max;
    }

    public long max() {
        return max;
    }

    /** How many more points the wallet can take; never negative. */
    public long room(PointWallet wallet) {
        return Math.max(0L, max - wallet.getBalance());
    }

    /** A product larger than the limit would sell keys that no wallet could ever redeem. */
    public void requireRedeemable(int points) {
        if (points > max) {
            throw new PointBalanceLimitException("Gói point không được lớn hơn " + max
                    + " point, là số point tối đa một ví được giữ.");
        }
    }
}
