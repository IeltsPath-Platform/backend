package com.ieltspath.access.application.usecase;

import com.ieltspath.access.application.command.CreditPointsCommand;
import com.ieltspath.access.application.result.PointCreditResult;
import com.ieltspath.access.domain.aggregate.PointWallet;
import com.ieltspath.access.domain.entity.PointCreditRequest;
import com.ieltspath.access.domain.entity.PointLedgerEntry;
import com.ieltspath.access.domain.exception.DuplicateIdempotencyException;
import com.ieltspath.access.domain.repository.PointCreditRequestRepository;
import com.ieltspath.access.domain.repository.PointLedgerRepository;
import com.ieltspath.access.domain.repository.PointWalletRepository;
import com.ieltspath.access.domain.vo.LearningRewardReason;
import com.ieltspath.access.domain.vo.PointTransactionType;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.Duration;
import java.util.Objects;
import java.util.UUID;

@Service
public class CreditPointsWriter {
    private final PointWalletRepository walletRepository;
    private final PointLedgerRepository ledgerRepository;
    private final PointCreditRequestRepository creditRequestRepository;
    private static final Duration WINDOW = Duration.ofHours(24);

    private final int dailyLimit;
    private final PointBalanceLimit balanceLimit;

    public CreditPointsWriter(PointWalletRepository walletRepository,
                              PointLedgerRepository ledgerRepository,
                              PointCreditRequestRepository creditRequestRepository,
                              @Value("${access.points.daily-earn-limit:20}") int dailyLimit,
                              PointBalanceLimit balanceLimit) {
        if (dailyLimit < 0) throw new IllegalArgumentException("Daily point earning limit cannot be negative");
        this.walletRepository = walletRepository;
        this.ledgerRepository = ledgerRepository;
        this.creditRequestRepository = creditRequestRepository;
        this.dailyLimit = dailyLimit;
        this.balanceLimit = balanceLimit;
    }

    @Transactional
    public PointCreditResult credit(CreditPointsCommand command) {
        creditRequestRepository.lock(command.idempotencyKey(), command.userId());

        var previous = creditRequestRepository.findByIdempotencyKey(command.idempotencyKey());
        if (previous.isPresent()) return replay(previous.get(), command);
        if (ledgerRepository.findByIdempotencyKey(command.idempotencyKey()).isPresent()) {
            throw new DuplicateIdempotencyException(command.idempotencyKey());
        }

        if (command.reason() == LearningRewardReason.AI_GRADING_REFUND) return refund(command);

        // A rolling 24 hours rather than a calendar day: a day boundary (UTC or the learner's) would let the limit be
        // used up just before it and again just after.
        long earnedToday = creditRequestRepository.sumGrantedSince(command.userId(), Instant.now().minus(WINDOW));
        int allowedToday = command.reason() == LearningRewardReason.BADGE
                ? command.amount()
                : (int) Math.min(command.amount(), Math.max(0L, (long) dailyLimit - earnedToday));
        PointWallet wallet = walletRepository.findByUserId(command.userId())
                .orElseGet(() -> PointWallet.create(command.userId()));
        // Every reward, badges included, only fills the wallet up to its limit; the rest is not owed later.
        int granted = (int) Math.min(allowedToday, balanceLimit.room(wallet));
        boolean capped = granted < command.amount();

        UUID transactionId = null;
        if (granted > 0) {
            wallet.credit(granted);
            PointWallet savedWallet = walletRepository.save(wallet);
            PointLedgerEntry ledgerEntry = ledgerRepository.saveAndFlush(PointLedgerEntry.create(
                    command.userId(), granted, savedWallet.getBalance(), PointTransactionType.LEARNING_REWARD,
                    command.reason().name(), command.referenceId(), command.idempotencyKey(), null));
            transactionId = ledgerEntry.getId();
            wallet = savedWallet;
        }

        PointCreditResult result = new PointCreditResult(granted, capped, wallet.getBalance(), transactionId);
        creditRequestRepository.save(new PointCreditRequest(command.idempotencyKey(), command.userId(),
                command.amount(), command.reason(), command.referenceId(), result.granted(), result.capped(),
                result.balance(), result.transactionId()));
        return result;
    }

    /**
     * Gives back the points of one AI grading debit. The reference is that debit's ledger entry: it must belong to the
     * learner, be an AI grading debit of at least the amount, and not be refunded yet. Refunds are not learning rewards,
     * so the daily earning limit does not apply and they do not count towards it.
     */
    private PointCreditResult refund(CreditPointsCommand command) {
        UUID debitId;
        try {
            debitId = UUID.fromString(command.referenceId());
        } catch (IllegalArgumentException notAnId) {
            throw new IllegalArgumentException("Refund reference is not a ledger entry id");
        }
        PointLedgerEntry debit = ledgerRepository.findById(debitId)
                .filter(entry -> entry.getUserId().equals(command.userId()))
                .filter(entry -> entry.getTransactionType() == PointTransactionType.AI_GRADING_DEBIT)
                .filter(entry -> -entry.getDelta() >= command.amount())
                .orElseThrow(() -> new IllegalArgumentException("Refund does not match an AI grading debit"));
        if (creditRequestRepository.existsForReference(LearningRewardReason.AI_GRADING_REFUND, debit.getId().toString())) {
            throw new IllegalArgumentException("AI grading debit already refunded");
        }

        PointWallet wallet = walletRepository.findByUserId(command.userId())
                .orElseGet(() -> PointWallet.create(command.userId()));
        wallet.credit(command.amount());
        PointWallet savedWallet = walletRepository.save(wallet);
        PointLedgerEntry ledgerEntry = ledgerRepository.saveAndFlush(PointLedgerEntry.create(
                command.userId(), command.amount(), savedWallet.getBalance(), PointTransactionType.AI_GRADING_REFUND,
                LearningRewardReason.AI_GRADING_REFUND.name(), command.referenceId(), command.idempotencyKey(), null));

        PointCreditResult result = new PointCreditResult(command.amount(), false, savedWallet.getBalance(),
                ledgerEntry.getId());
        creditRequestRepository.save(new PointCreditRequest(command.idempotencyKey(), command.userId(),
                command.amount(), command.reason(), command.referenceId(), result.granted(), result.capped(),
                result.balance(), result.transactionId()));
        return result;
    }

    private static PointCreditResult replay(PointCreditRequest request, CreditPointsCommand command) {
        boolean sameRequest = request.userId().equals(command.userId())
                && request.amount() == command.amount()
                && request.reason() == command.reason()
                && Objects.equals(request.referenceId(), command.referenceId());
        if (!sameRequest) throw new DuplicateIdempotencyException(command.idempotencyKey());
        return new PointCreditResult(request.granted(), request.capped(), request.balance(), request.transactionId());
    }
}
