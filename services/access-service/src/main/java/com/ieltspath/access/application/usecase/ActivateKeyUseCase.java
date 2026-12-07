package com.ieltspath.access.application.usecase;

import com.ieltspath.access.application.command.ActivateKeyCommand;
import com.ieltspath.access.application.result.ActivationResult;
import com.ieltspath.access.domain.aggregate.ActivationKey;
import com.ieltspath.access.domain.aggregate.KeyProduct;
import com.ieltspath.access.domain.aggregate.Plan;
import com.ieltspath.access.domain.aggregate.PointWallet;
import com.ieltspath.access.domain.aggregate.Subscription;
import com.ieltspath.access.domain.entity.KeyActivation;
import com.ieltspath.access.domain.entity.OutboxEvent;
import com.ieltspath.access.domain.entity.PointLedgerEntry;
import com.ieltspath.access.domain.exception.ActivationKeyNotFoundException;
import com.ieltspath.access.domain.exception.DuplicateIdempotencyException;
import com.ieltspath.access.domain.exception.KeyProductNotFoundException;
import com.ieltspath.access.domain.exception.PointBalanceLimitException;
import com.ieltspath.access.domain.exception.EmailNotVerifiedException;
import com.ieltspath.access.domain.exception.PlanNotFoundException;
import com.ieltspath.access.domain.repository.UserEmailVerificationRepository;
import com.ieltspath.access.domain.repository.*;
import com.ieltspath.access.domain.vo.ActivationKeyCode;
import com.ieltspath.access.domain.vo.KeyType;
import com.ieltspath.access.domain.vo.PointTransactionType;
import com.ieltspath.access.domain.vo.SubscriptionSourceType;
import com.ieltspath.events.access.SubscriptionGrantedV1;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

@Service
@Transactional
public class ActivateKeyUseCase {

    private final ActivationKeyRepository activationKeyRepository;
    private final KeyProductRepository keyProductRepository;
    private final KeyActivationRepository keyActivationRepository;
    private final PointWalletRepository pointWalletRepository;
    private final PointLedgerRepository pointLedgerRepository;
    private final SubscriptionRepository subscriptionRepository;
    private final OutboxEventRepository outboxEventRepository;
    private final UserEmailVerificationRepository userEmailVerificationRepository;
    private final PlanRepository planRepository;
    private final ObjectMapper objectMapper;
    private final PointBalanceLimit balanceLimit;

    public ActivateKeyUseCase(
            ActivationKeyRepository activationKeyRepository,
            KeyProductRepository keyProductRepository,
            KeyActivationRepository keyActivationRepository,
            PointWalletRepository pointWalletRepository,
            PointLedgerRepository pointLedgerRepository,
            SubscriptionRepository subscriptionRepository,
            OutboxEventRepository outboxEventRepository,
            UserEmailVerificationRepository userEmailVerificationRepository,
            PlanRepository planRepository,
            ObjectMapper objectMapper,
            PointBalanceLimit balanceLimit
    ) {
        this.activationKeyRepository = activationKeyRepository;
        this.keyProductRepository = keyProductRepository;
        this.keyActivationRepository = keyActivationRepository;
        this.pointWalletRepository = pointWalletRepository;
        this.pointLedgerRepository = pointLedgerRepository;
        this.subscriptionRepository = subscriptionRepository;
        this.outboxEventRepository = outboxEventRepository;
        this.userEmailVerificationRepository = userEmailVerificationRepository;
        this.planRepository = planRepository;
        this.objectMapper = objectMapper;
        this.balanceLimit = balanceLimit;
    }

    public ActivationResult execute(ActivateKeyCommand command) {
        // Idempotency check
        Optional<KeyActivation> existingActivation = keyActivationRepository.findByIdempotencyKey(command.idempotencyKey());
        if (existingActivation.isPresent()) {
            KeyActivation act = existingActivation.get();
            // A replay is only valid for the same learner redeeming the same key; anything else is key reuse.
            if (!act.getUserId().equals(command.userId())) {
                throw new DuplicateIdempotencyException(command.idempotencyKey());
            }
            UUID replayedKeyId = activationKeyRepository
                    .findByCodeHash(ActivationKeyCode.fromRawKey(command.rawKey()).codeHash())
                    .map(ActivationKey::getId)
                    .orElse(null);
            if (!act.getKeyId().equals(replayedKeyId)) {
                throw new DuplicateIdempotencyException(command.idempotencyKey());
            }
            Long balance = act.getProductType() == KeyType.POINTS
                    ? pointWalletRepository.findByUserId(command.userId()).map(PointWallet::getBalance).orElse(0L)
                    : null;
            Instant endsAt = act.getProductType() == KeyType.PREMIUM
                    ? subscriptionRepository.findActiveByUserId(command.userId()).map(Subscription::getEndsAt).orElse(null)
                    : null;
            return new ActivationResult(
                    act.getId(), act.getKeyId(), act.getUserId(), act.getProductType(),
                    act.getPointsGranted(), act.getPremiumDaysGranted(), act.getHumanGradingCreditsGranted(),
                    act.getActivatedAt(), balance, endsAt
            );
        }

        // Redeeming a key grants access: the learner must have proven the email address first.
        if (!userEmailVerificationRepository.isVerified(command.userId())) {
            throw new EmailNotVerifiedException();
        }

        ActivationKeyCode keyCode = ActivationKeyCode.fromRawKey(command.rawKey());
        ActivationKey key = activationKeyRepository.findByCodeHash(keyCode.codeHash())
                .orElseThrow(() -> new ActivationKeyNotFoundException("Mã kích hoạt không hợp lệ", true));

        key.redeem();

        KeyProduct product = keyProductRepository.findById(key.getProductId())
                .orElseThrow(() -> new KeyProductNotFoundException(key.getProductId()));

        UUID activationId = UUID.randomUUID();
        Long newBalance = null;
        Instant subEndsAt = null;

        if (product.isPointsProduct()) {
            int points = product.getPointsAmount() != null ? product.getPointsAmount() : 0;
            PointWallet wallet = pointWalletRepository.findByUserId(command.userId())
                    .orElseGet(() -> PointWallet.create(command.userId()));
            // Refused as a whole, so the transaction rolls back and the key can still be redeemed later.
            if (points > balanceLimit.room(wallet)) {
                throw new PointBalanceLimitException("Ví chỉ giữ tối đa " + balanceLimit.max() + " point, bạn đang có "
                        + wallet.getBalance() + " point nên chưa nhận thêm được " + points
                        + " point. Mã vẫn chưa bị dùng, bạn có thể kích hoạt sau khi dùng bớt point.");
            }
            wallet.credit(points);
            pointWalletRepository.save(wallet);
            newBalance = wallet.getBalance();

            PointLedgerEntry ledgerEntry = PointLedgerEntry.create(
                    command.userId(),
                    points,
                    newBalance,
                    PointTransactionType.KEY_CREDIT,
                    "KEY_ACTIVATION",
                    activationId,
                    command.idempotencyKey(),
                    "Kích hoạt mã nạp point: " + product.getName()
            );
            pointLedgerRepository.save(ledgerEntry);

            KeyActivation keyActivation = new KeyActivation(
                    activationId, key.getId(), command.userId(), KeyType.POINTS,
                    points, 0, 0, Instant.now(), command.idempotencyKey()
            );
            keyActivationRepository.save(keyActivation);

            outboxEventRepository.save(OutboxEvent.create(
                    "PointWallet", command.userId(), "PointCredited",
                    String.format("{\"userId\":\"%s\",\"points\":%d,\"balance\":%d}", command.userId(), points, newBalance)
            ));
        } else {
            int days = product.getPremiumDays() != null ? product.getPremiumDays() : 0;
            int credits = product.getHumanGradingCredits() != null ? product.getHumanGradingCredits() : 0;

            subscriptionRepository.lockUserSlot(command.userId());
            subscriptionRepository.expireLapsed(command.userId(), Instant.now());
            Optional<Subscription> activeSub = subscriptionRepository.findActiveByUserId(command.userId());
            Subscription subscription;
            if (activeSub.isPresent()) {
                subscription = activeSub.get();
                subscription.extend(days, credits);
            } else {
                subscription = Subscription.create(
                        command.userId(), product.getPlanId(), SubscriptionSourceType.ACTIVATION_KEY,
                        activationId, days, credits
                );
            }
            subscriptionRepository.save(subscription);
            subEndsAt = subscription.getEndsAt();

            KeyActivation keyActivation = new KeyActivation(
                    activationId, key.getId(), command.userId(), KeyType.PREMIUM,
                    0, days, credits, Instant.now(), command.idempotencyKey()
            );
            keyActivationRepository.save(keyActivation);

            outboxEventRepository.save(OutboxEvent.create(
                    "Subscription", subscription.getId(), "SubscriptionChanged",
                    String.format("{\"userId\":\"%s\",\"subscriptionId\":\"%s\",\"endsAt\":\"%s\",\"credits\":%d}",
                            command.userId(), subscription.getId(), subEndsAt, subscription.getRemainingCredits())
            ));
            announcePremium(subscription);
        }

        activationKeyRepository.save(key);

        return new ActivationResult(
                activationId, key.getId(), command.userId(), product.getKeyType(),
                product.getPointsAmount() != null ? product.getPointsAmount() : 0,
                product.getPremiumDays() != null ? product.getPremiumDays() : 0,
                product.getHumanGradingCredits() != null ? product.getHumanGradingCredits() : 0,
                Instant.now(), newBalance, subEndsAt
        );
    }

    /** Tells the learner about the Premium access; written with the activation, so a replayed request announces nothing. */
    private void announcePremium(Subscription subscription) {
        Plan plan = planRepository.findById(subscription.getPlanId())
                .orElseThrow(() -> new PlanNotFoundException(subscription.getPlanId()));
        UUID eventId = UUID.randomUUID();
        SubscriptionGrantedV1 event = new SubscriptionGrantedV1(eventId, SubscriptionGrantedV1.EVENT_TYPE, Instant.now(),
                subscription.getUserId(), subscription.getId(), plan.getCode(), databasePrecision(subscription.getEndsAt()));
        try {
            outboxEventRepository.save(OutboxEvent.create(eventId, "Subscription", subscription.getId(),
                    "SubscriptionGranted", objectMapper.writeValueAsString(event)));
        } catch (JsonProcessingException exception) {
            throw new IllegalStateException("Subscription granted event could not be serialized", exception);
        }
    }

    /** PostgreSQL keeps microseconds, so the announced end matches what is read back from the database. */
    private static Instant databasePrecision(Instant value) {
        if (value == null) return null;
        long micros = (value.getNano() + 500L) / 1_000L;
        return Instant.ofEpochSecond(value.getEpochSecond() + micros / 1_000_000L,
                (micros % 1_000_000L) * 1_000L);
    }
}
