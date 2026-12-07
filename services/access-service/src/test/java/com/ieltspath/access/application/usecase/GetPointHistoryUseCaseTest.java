package com.ieltspath.access.application.usecase;

import com.ieltspath.access.domain.repository.PointLedgerRepository;
import com.ieltspath.access.domain.vo.PointDirection;
import com.ieltspath.access.domain.vo.PointTransactionType;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.UUID;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class GetPointHistoryUseCaseTest {

    private final PointLedgerRepository ledger = mock(PointLedgerRepository.class);

    @Test
    void passesTheFilterOnAndBoundsThePage() {
        UUID userId = UUID.randomUUID();
        when(ledger.findByUserId(userId, PointTransactionType.HEART_REFILL_DEBIT, PointDirection.OUT, 0, 100))
                .thenReturn(List.of());

        new GetPointHistoryUseCase(ledger)
                .execute(userId, PointTransactionType.HEART_REFILL_DEBIT, PointDirection.OUT, -5, 5000);

        verify(ledger).findByUserId(userId, PointTransactionType.HEART_REFILL_DEBIT, PointDirection.OUT, 0, 100);
    }
}
