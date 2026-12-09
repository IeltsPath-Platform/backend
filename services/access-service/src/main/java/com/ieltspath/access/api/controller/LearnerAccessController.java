package com.ieltspath.access.api.controller;

import com.ieltspath.commonsecurity.authorization.LearnerOnly;

import com.ieltspath.access.api.dto.request.ActivateKeyRequest;
import com.ieltspath.access.api.dto.response.ActivationResponse;
import com.ieltspath.access.api.dto.response.PointLedgerResponse;
import com.ieltspath.access.api.dto.response.PointWalletResponse;
import com.ieltspath.access.api.dto.response.SubscriptionResponse;
import com.ieltspath.access.application.command.ActivateKeyCommand;
import com.ieltspath.access.application.usecase.ActivateKeyUseCase;
import com.ieltspath.access.application.usecase.GetPointHistoryUseCase;
import com.ieltspath.access.application.usecase.GetUserPointWalletUseCase;
import com.ieltspath.access.application.usecase.GetUserSubscriptionUseCase;
import com.ieltspath.access.domain.vo.PointDirection;
import com.ieltspath.access.domain.vo.PointTransactionType;
import com.ieltspath.commonsecurity.currentuser.CurrentUserProvider;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/access/me")
@RequiredArgsConstructor
@LearnerOnly
public class LearnerAccessController {

    private final CurrentUserProvider currentUserProvider;
    private final GetUserSubscriptionUseCase getUserSubscriptionUseCase;
    private final GetUserPointWalletUseCase getUserPointWalletUseCase;
    private final GetPointHistoryUseCase getPointHistoryUseCase;
    private final ActivateKeyUseCase activateKeyUseCase;

    @GetMapping("/subscription")
    public ResponseEntity<SubscriptionResponse> getMySubscription() {
        UUID userId = currentUserProvider.requireUserId();
        return getUserSubscriptionUseCase.execute(userId)
                .map(SubscriptionResponse::from)
                .map(ResponseEntity::ok)
                .orElse(ResponseEntity.noContent().build());
    }

    @GetMapping("/points")
    public PointWalletResponse getMyPoints() {
        UUID userId = currentUserProvider.requireUserId();
        return PointWalletResponse.from(getUserPointWalletUseCase.execute(userId));
    }

    @GetMapping("/points/history")
    public List<PointLedgerResponse> getMyPointHistory(
            @RequestParam(name = "offset", defaultValue = "0") int offset,
            @RequestParam(name = "limit", defaultValue = "20") int limit,
            @RequestParam(name = "type", required = false) PointTransactionType type,
            @RequestParam(name = "direction", required = false) PointDirection direction
    ) {
        UUID userId = currentUserProvider.requireUserId();
        return getPointHistoryUseCase.execute(userId, type, direction, offset, limit).stream()
                .map(PointLedgerResponse::from)
                .toList();
    }

    @PostMapping("/keys/activate")
    public ActivationResponse activateKey(@Valid @RequestBody ActivateKeyRequest request) {
        UUID userId = currentUserProvider.requireUserId();
        return ActivationResponse.from(activateKeyUseCase.execute(
                new ActivateKeyCommand(userId, request.rawKey(), request.idempotencyKey())
        ));
    }
}
