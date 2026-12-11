package com.ieltspath.access.domain.aggregate;

import com.ieltspath.access.domain.exception.InsufficientCreditsException;
import com.ieltspath.access.domain.vo.SubscriptionSourceType;
import com.ieltspath.access.domain.vo.SubscriptionStatus;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.UUID;

/**
 * A premium subscription. The human grading credits are a daily allowance: {@code humanGradingCreditsTotal}
 * is the number of credits available each calendar day (in {@link #QUOTA_ZONE}) and {@code humanGradingCreditsUsed}
 * counts the ones spent on {@code humanGradingCreditsDay}. Once the day changes the counter starts over.
 */
public class Subscription {

    public static final ZoneId QUOTA_ZONE = ZoneId.of("Asia/Ho_Chi_Minh");

    private final UUID id;
    private final UUID userId;
    private final UUID planId;
    private SubscriptionStatus status;
    private final Instant startsAt;
    private Instant endsAt;
    private final SubscriptionSourceType sourceType;
    private final UUID sourceReferenceId;
    private int humanGradingCreditsTotal;
    private int humanGradingCreditsUsed;
    private LocalDate humanGradingCreditsDay;
    private Instant cancelledAt;
    private long rowVersion;
    private final Instant createdAt;
    private Instant updatedAt;

    public Subscription(UUID id, UUID userId, UUID planId, SubscriptionStatus status, Instant startsAt, Instant endsAt, SubscriptionSourceType sourceType, UUID sourceReferenceId, int humanGradingCreditsTotal, int humanGradingCreditsUsed, Instant cancelledAt, long rowVersion, Instant createdAt, Instant updatedAt) {
        this(id, userId, planId, status, startsAt, endsAt, sourceType, sourceReferenceId, humanGradingCreditsTotal, humanGradingCreditsUsed, null, cancelledAt, rowVersion, createdAt, updatedAt);
    }

    public Subscription(UUID id, UUID userId, UUID planId, SubscriptionStatus status, Instant startsAt, Instant endsAt, SubscriptionSourceType sourceType, UUID sourceReferenceId, int humanGradingCreditsTotal, int humanGradingCreditsUsed, LocalDate humanGradingCreditsDay, Instant cancelledAt, long rowVersion, Instant createdAt, Instant updatedAt) {
        this.humanGradingCreditsDay = humanGradingCreditsDay;
        this.id = id;
        this.userId = userId;
        this.planId = planId;
        this.status = status;
        this.startsAt = startsAt != null ? startsAt : Instant.now();
        this.endsAt = endsAt;
        this.sourceType = sourceType;
        this.sourceReferenceId = sourceReferenceId;
        this.humanGradingCreditsTotal = humanGradingCreditsTotal;
        this.humanGradingCreditsUsed = humanGradingCreditsUsed;
        this.cancelledAt = cancelledAt;
        this.rowVersion = rowVersion;
        this.createdAt = createdAt != null ? createdAt : Instant.now();
        this.updatedAt = updatedAt != null ? updatedAt : Instant.now();
    }

    public static Subscription create(UUID userId, UUID planId, SubscriptionSourceType sourceType, UUID sourceReferenceId, int durationDays, int humanGradingCredits) {
        Instant now = Instant.now();
        Instant ends = now.plus(durationDays, ChronoUnit.DAYS);
        return new Subscription(UUID.randomUUID(), userId, planId, SubscriptionStatus.ACTIVE, now, ends, sourceType, sourceReferenceId, humanGradingCredits, 0, null, 0L, now, now);
    }

    public UUID getId() {
        return id;
    }

    public UUID getUserId() {
        return userId;
    }

    public UUID getPlanId() {
        return planId;
    }

    public SubscriptionStatus getStatus() {
        return status;
    }

    public Instant getStartsAt() {
        return startsAt;
    }

    public Instant getEndsAt() {
        return endsAt;
    }

    public SubscriptionSourceType getSourceType() {
        return sourceType;
    }

    public UUID getSourceReferenceId() {
        return sourceReferenceId;
    }

    public int getHumanGradingCreditsTotal() {
        return humanGradingCreditsTotal;
    }

    /** Raw stored counter; it belongs to {@link #getHumanGradingCreditsDay()}, use {@link #getCreditsUsedToday()} for display. */
    public int getHumanGradingCreditsUsed() {
        return humanGradingCreditsUsed;
    }

    public LocalDate getHumanGradingCreditsDay() {
        return humanGradingCreditsDay;
    }

    public Instant getCancelledAt() {
        return cancelledAt;
    }

    public long getRowVersion() {
        return rowVersion;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }

    public boolean isActive() {
        return status == SubscriptionStatus.ACTIVE && (endsAt == null || endsAt.isAfter(Instant.now()));
    }

    public static LocalDate quotaDay(Instant instant) {
        return instant.atZone(QUOTA_ZONE).toLocalDate();
    }

    /** Credits already spent today; yesterday's spending does not count. */
    public int getCreditsUsedToday() {
        return today().equals(humanGradingCreditsDay) ? humanGradingCreditsUsed : 0;
    }

    /** Credits still available today. */
    public int getRemainingCredits() {
        return Math.max(0, humanGradingCreditsTotal - getCreditsUsedToday());
    }

    /**
     * Extending keeps the larger daily allowance of the two packages; stacking a second package
     * lengthens the subscription but does not add up the daily credits.
     */
    public void extend(int additionalDays, int dailyCredits) {
        if (status != SubscriptionStatus.ACTIVE) {
            throw new IllegalStateException("Chỉ gia hạn được gói đang hoạt động.");
        }
        Instant baseTime = (endsAt != null && endsAt.isAfter(Instant.now())) ? endsAt : Instant.now();
        this.endsAt = baseTime.plus(additionalDays, ChronoUnit.DAYS);
        this.humanGradingCreditsTotal = Math.max(this.humanGradingCreditsTotal, dailyCredits);
        this.updatedAt = Instant.now();
    }

    public void expire() {
        if (!status.canMoveTo(SubscriptionStatus.EXPIRED)) {
            throw new IllegalStateException("Chỉ gói đang hoạt động mới chuyển sang hết hạn được.");
        }
        this.status = SubscriptionStatus.EXPIRED;
        this.updatedAt = Instant.now();
    }

    public void consumeHumanGradingCredit() {
        if (!isActive()) {
            throw new IllegalStateException("Cannot consume credit on inactive subscription");
        }
        if (getRemainingCredits() <= 0) {
            throw new InsufficientCreditsException(id, getRemainingCredits());
        }
        LocalDate today = today();
        if (!today.equals(humanGradingCreditsDay)) {
            this.humanGradingCreditsUsed = 0;
            this.humanGradingCreditsDay = today;
        }
        this.humanGradingCreditsUsed++;
        this.updatedAt = Instant.now();
    }

    public void refundHumanGradingCredit() {
        refundHumanGradingCredit(today());
    }

    /**
     * Gives back a credit spent on {@code consumedDay}. A credit spent on an earlier day has already
     * been replaced by the new day's allowance, so there is nothing to give back.
     */
    public void refundHumanGradingCredit(LocalDate consumedDay) {
        if (humanGradingCreditsDay == null || !humanGradingCreditsDay.equals(consumedDay)) {
            return;
        }
        if (humanGradingCreditsUsed <= 0) {
            throw new IllegalStateException("No consumed human grading credit to refund");
        }
        this.humanGradingCreditsUsed--;
        this.updatedAt = Instant.now();
    }

    private static LocalDate today() {
        return quotaDay(Instant.now());
    }

    public void cancel() {
        if (status == SubscriptionStatus.CANCELLED) return;
        if (!status.canMoveTo(SubscriptionStatus.CANCELLED)) {
            throw new IllegalStateException("Chỉ huỷ được gói đang hoạt động.");
        }
        this.status = SubscriptionStatus.CANCELLED;
        this.cancelledAt = Instant.now();
        this.updatedAt = Instant.now();
    }
}
