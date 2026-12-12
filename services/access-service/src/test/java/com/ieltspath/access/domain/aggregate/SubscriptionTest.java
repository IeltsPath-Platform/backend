package com.ieltspath.access.domain.aggregate;

import com.ieltspath.access.domain.exception.InsufficientCreditsException;
import com.ieltspath.access.domain.vo.HumanGradingCreditSource;
import com.ieltspath.access.domain.vo.SubscriptionSourceType;
import com.ieltspath.access.domain.vo.SubscriptionStatus;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class SubscriptionTest {

    @Test
    @DisplayName("Should create active subscription with endsAt and human grading credits")
    void shouldCreateActiveSubscription() {
        UUID userId = UUID.randomUUID();
        UUID planId = UUID.randomUUID();

        Subscription sub = Subscription.create(userId, planId, SubscriptionSourceType.ACTIVATION_KEY, UUID.randomUUID(), 30, 4);

        assertThat(sub.getUserId()).isEqualTo(userId);
        assertThat(sub.getPlanId()).isEqualTo(planId);
        assertThat(sub.getStatus()).isEqualTo(SubscriptionStatus.ACTIVE);
        assertThat(sub.isActive()).isTrue();
        assertThat(sub.getHumanGradingCreditsTotal()).isEqualTo(4);
        assertThat(sub.getHumanGradingCreditsUsed()).isZero();
        assertThat(sub.getRemainingCredits()).isEqualTo(4);
        assertThat(sub.getEndsAt()).isAfter(Instant.now().plus(29, ChronoUnit.DAYS));
    }

    @Test
    @DisplayName("Extending lengthens the subscription and keeps the same daily allowance of an equal package")
    void shouldExtendSubscription() {
        Subscription sub = Subscription.create(UUID.randomUUID(), UUID.randomUUID(), SubscriptionSourceType.ACTIVATION_KEY, UUID.randomUUID(), 30, 4);
        Instant firstEndsAt = sub.getEndsAt();

        sub.extend(30, 4);

        assertThat(sub.getEndsAt()).isAfter(firstEndsAt.plus(29, ChronoUnit.DAYS));
        assertThat(sub.getHumanGradingCreditsTotal()).isEqualTo(4);
        assertThat(sub.getRemainingCredits()).isEqualTo(4);
    }

    @Test
    @DisplayName("Extending with a bigger package raises the daily allowance and a smaller one does not lower it")
    void shouldKeepTheLargerDailyAllowanceWhenExtending() {
        Subscription sub = Subscription.create(UUID.randomUUID(), UUID.randomUUID(), SubscriptionSourceType.ACTIVATION_KEY, UUID.randomUUID(), 30, 4);

        sub.extend(90, 8);
        assertThat(sub.getHumanGradingCreditsTotal()).isEqualTo(8);

        sub.extend(30, 4);
        assertThat(sub.getHumanGradingCreditsTotal()).isEqualTo(8);
    }

    @Test
    @DisplayName("Credits spent on an earlier day do not count today")
    void shouldStartANewDayWithTheFullAllowance() {
        LocalDate yesterday = Subscription.quotaDay(Instant.now()).minusDays(1);
        Subscription sub = subscriptionWithUsage(4, 4, yesterday);

        assertThat(sub.getCreditsUsedToday()).isZero();
        assertThat(sub.getRemainingCredits()).isEqualTo(4);

        sub.consumeHumanGradingCredit();

        assertThat(sub.getCreditsUsedToday()).isEqualTo(1);
        assertThat(sub.getRemainingCredits()).isEqualTo(3);
        assertThat(sub.getHumanGradingCreditsDay()).isEqualTo(Subscription.quotaDay(Instant.now()));
    }

    @Test
    @DisplayName("A spent allowance blocks further credits today")
    void shouldRefuseWhenTodayAllowanceIsSpent() {
        Subscription sub = subscriptionWithUsage(4, 4, Subscription.quotaDay(Instant.now()));

        assertThat(sub.getRemainingCredits()).isZero();
        assertThatThrownBy(sub::consumeHumanGradingCredit).isInstanceOf(InsufficientCreditsException.class);
    }

    @Test
    @DisplayName("A credit of an earlier day comes back as a bonus credit and leaves today's counter alone")
    void shouldTurnAnEarlierDayRefundIntoABonusCredit() {
        LocalDate today = Subscription.quotaDay(Instant.now());
        Subscription sub = subscriptionWithUsage(4, 2, today);

        sub.refundHumanGradingCredit(HumanGradingCreditSource.DAILY, today.minusDays(1));

        assertThat(sub.getCreditsUsedToday()).isEqualTo(2);
        assertThat(sub.getHumanGradingBonusCredits()).isEqualTo(1);
        assertThat(sub.getRemainingCredits()).isEqualTo(3);
    }

    @Test
    @DisplayName("The earlier day refund also counts when nothing was spent today yet")
    void shouldGiveABonusCreditWhenTheCounterStillBelongsToAnEarlierDay() {
        LocalDate yesterday = Subscription.quotaDay(Instant.now()).minusDays(1);
        Subscription sub = subscriptionWithUsage(4, 1, yesterday);

        sub.refundHumanGradingCredit(HumanGradingCreditSource.DAILY, yesterday);

        assertThat(sub.getHumanGradingBonusCredits()).isEqualTo(1);
        assertThat(sub.getRemainingCredits()).isEqualTo(5);
    }

    @Test
    @DisplayName("Today's allowance is spent before the bonus credits")
    void shouldSpendTheDailyAllowanceFirst() {
        Subscription sub = subscriptionWithBonus(2, 1, Subscription.quotaDay(Instant.now()), 1);

        assertThat(sub.consumeHumanGradingCredit()).isEqualTo(HumanGradingCreditSource.DAILY);
        assertThat(sub.getHumanGradingBonusCredits()).isEqualTo(1);

        assertThat(sub.consumeHumanGradingCredit()).isEqualTo(HumanGradingCreditSource.BONUS);
        assertThat(sub.getHumanGradingBonusCredits()).isZero();
        assertThat(sub.getCreditsUsedToday()).isEqualTo(2);

        assertThatThrownBy(sub::consumeHumanGradingCredit).isInstanceOf(InsufficientCreditsException.class);
    }

    @Test
    @DisplayName("A refunded bonus credit is a bonus credit again, whenever it was spent")
    void shouldReturnABonusCreditToTheBonus() {
        LocalDate today = Subscription.quotaDay(Instant.now());
        Subscription sub = subscriptionWithBonus(4, 4, today, 0);

        sub.refundHumanGradingCredit(HumanGradingCreditSource.BONUS, today);
        sub.refundHumanGradingCredit(HumanGradingCreditSource.BONUS, today.minusDays(3));

        assertThat(sub.getHumanGradingBonusCredits()).isEqualTo(2);
        assertThat(sub.getCreditsUsedToday()).isEqualTo(4);
    }

    @Test
    @DisplayName("Extending keeps the bonus credits, and a new day adds them to the full allowance")
    void shouldKeepBonusCreditsAcrossDaysAndExtensions() {
        Subscription sub = subscriptionWithBonus(4, 4, Subscription.quotaDay(Instant.now()).minusDays(1), 2);

        sub.extend(30, 4);

        assertThat(sub.getHumanGradingBonusCredits()).isEqualTo(2);
        assertThat(sub.getRemainingCredits()).isEqualTo(6);
    }

    @Test
    @DisplayName("Refunding a credit spent today gives it back")
    void shouldRefundACreditSpentToday() {
        LocalDate today = Subscription.quotaDay(Instant.now());
        Subscription sub = subscriptionWithUsage(4, 2, today);

        sub.refundHumanGradingCredit(HumanGradingCreditSource.DAILY, today);

        assertThat(sub.getCreditsUsedToday()).isEqualTo(1);
        assertThat(sub.getHumanGradingBonusCredits()).isZero();
        assertThat(sub.getRemainingCredits()).isEqualTo(3);
    }

    private static Subscription subscriptionWithBonus(int daily, int used, LocalDate day, int bonus) {
        Instant now = Instant.now();
        return new Subscription(UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(), SubscriptionStatus.ACTIVE,
                now.minus(5, ChronoUnit.DAYS), now.plus(25, ChronoUnit.DAYS), SubscriptionSourceType.ACTIVATION_KEY,
                UUID.randomUUID(), daily, used, day, bonus, null, 0, null, null);
    }

    private static Subscription subscriptionWithUsage(int daily, int used, LocalDate day) {
        Instant now = Instant.now();
        return new Subscription(UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(), SubscriptionStatus.ACTIVE,
                now.minus(5, ChronoUnit.DAYS), now.plus(25, ChronoUnit.DAYS), SubscriptionSourceType.ACTIVATION_KEY,
                UUID.randomUUID(), daily, used, day, null, 0, null, null);
    }

    @Test
    @DisplayName("Should consume human grading credit correctly")
    void shouldConsumeHumanGradingCredit() {
        Subscription sub = Subscription.create(UUID.randomUUID(), UUID.randomUUID(), SubscriptionSourceType.ACTIVATION_KEY, UUID.randomUUID(), 30, 2);

        sub.consumeHumanGradingCredit();
        assertThat(sub.getRemainingCredits()).isEqualTo(1);
        assertThat(sub.getHumanGradingCreditsUsed()).isEqualTo(1);

        sub.consumeHumanGradingCredit();
        assertThat(sub.getRemainingCredits()).isZero();
        assertThat(sub.getHumanGradingCreditsUsed()).isEqualTo(2);

        assertThatThrownBy(sub::consumeHumanGradingCredit)
                .isInstanceOf(InsufficientCreditsException.class);
    }

    @Test
    @DisplayName("Should cancel subscription correctly")
    void shouldCancelSubscription() {
        Subscription sub = Subscription.create(UUID.randomUUID(), UUID.randomUUID(), SubscriptionSourceType.ACTIVATION_KEY, UUID.randomUUID(), 30, 4);
        sub.cancel();

        assertThat(sub.getStatus()).isEqualTo(SubscriptionStatus.CANCELLED);
        assertThat(sub.isActive()).isFalse();
        assertThat(sub.getCancelledAt()).isNotNull();
    }

    @Test
    @DisplayName("An active subscription can expire")
    void shouldExpireActiveSubscription() {
        Subscription sub = Subscription.create(UUID.randomUUID(), UUID.randomUUID(), SubscriptionSourceType.ACTIVATION_KEY, UUID.randomUUID(), 30, 4);

        sub.expire();

        assertThat(sub.getStatus()).isEqualTo(SubscriptionStatus.EXPIRED);
        assertThat(sub.isActive()).isFalse();
    }

    @Test
    @DisplayName("A final subscription cannot expire again")
    void shouldRejectExpireForFinalSubscription() {
        Subscription sub = new Subscription(UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(), SubscriptionStatus.EXPIRED,
                Instant.now().minus(30, ChronoUnit.DAYS), Instant.now().minus(1, ChronoUnit.DAYS),
                SubscriptionSourceType.ACTIVATION_KEY, UUID.randomUUID(), 0, 0, null, 0, null, null);

        assertThatThrownBy(sub::expire)
                .isInstanceOf(IllegalStateException.class)
                .hasMessage("Chỉ gói đang hoạt động mới chuyển sang hết hạn được.");
    }

    @Test
    @DisplayName("A final subscription cannot be extended or cancelled")
    void shouldRejectMovesFromFinalSubscription() {
        Subscription sub = new Subscription(UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(), SubscriptionStatus.EXPIRED,
                Instant.now().minus(30, ChronoUnit.DAYS), Instant.now().minus(1, ChronoUnit.DAYS),
                SubscriptionSourceType.ACTIVATION_KEY, UUID.randomUUID(), 0, 0, null, 0, null, null);

        assertThatThrownBy(() -> sub.extend(30, 0)).isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(sub::cancel).isInstanceOf(IllegalStateException.class);
        assertThat(sub.getStatus()).isEqualTo(SubscriptionStatus.EXPIRED);
    }

    @Test
    @DisplayName("A cancelled subscription cannot use a credit")
    void shouldRefuseCreditOnCancelledSubscription() {
        Subscription sub = Subscription.create(UUID.randomUUID(), UUID.randomUUID(), SubscriptionSourceType.ACTIVATION_KEY, UUID.randomUUID(), 30, 4);
        sub.cancel();

        assertThatThrownBy(sub::consumeHumanGradingCredit)
                .isInstanceOf(IllegalStateException.class)
                .hasMessage("Cannot consume credit on inactive subscription");
        assertThat(sub.getRemainingCredits()).isEqualTo(4);
    }

    @Test
    @DisplayName("Extending an ended subscription counts from now")
    void shouldExtendEndedSubscriptionFromNow() {
        Instant now = Instant.now();
        Subscription sub = new Subscription(UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(), SubscriptionStatus.ACTIVE,
                now.minus(35, ChronoUnit.DAYS), now.minus(5, ChronoUnit.DAYS), SubscriptionSourceType.ACTIVATION_KEY,
                UUID.randomUUID(), 0, 0, null, 0, null, null);

        sub.extend(30, 0);

        assertThat(sub.getEndsAt()).isAfter(now.plus(29, ChronoUnit.DAYS)).isBefore(now.plus(31, ChronoUnit.DAYS));
        assertThat(sub.isActive()).isTrue();
    }

    @Test
    @DisplayName("A credit cannot be refunded when none was used today")
    void shouldRefuseRefundWithoutUsedCredit() {
        Subscription sub = Subscription.create(UUID.randomUUID(), UUID.randomUUID(), SubscriptionSourceType.ACTIVATION_KEY, UUID.randomUUID(), 30, 2);
        LocalDate today = Subscription.quotaDay(Instant.now());
        sub.consumeHumanGradingCredit();
        sub.refundHumanGradingCredit(HumanGradingCreditSource.DAILY, today);

        assertThatThrownBy(() -> sub.refundHumanGradingCredit(HumanGradingCreditSource.DAILY, today))
                .isInstanceOf(IllegalStateException.class)
                .hasMessage("No consumed human grading credit to refund");
        assertThat(sub.getHumanGradingCreditsUsed()).isZero();
    }
}
