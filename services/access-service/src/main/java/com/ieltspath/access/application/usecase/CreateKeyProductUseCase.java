package com.ieltspath.access.application.usecase;

import com.ieltspath.access.application.command.CreateKeyProductCommand;
import com.ieltspath.access.application.result.KeyProductResult;
import com.ieltspath.access.domain.aggregate.KeyProduct;
import com.ieltspath.access.domain.repository.KeyProductRepository;
import com.ieltspath.access.domain.vo.KeyType;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional
public class CreateKeyProductUseCase {

    private final KeyProductRepository keyProductRepository;

    private final PointBalanceLimit balanceLimit;

    public CreateKeyProductUseCase(KeyProductRepository keyProductRepository, PointBalanceLimit balanceLimit) {
        this.keyProductRepository = keyProductRepository;
        this.balanceLimit = balanceLimit;
    }

    public KeyProductResult execute(CreateKeyProductCommand command) {
        KeyProduct product;
        if (command.keyType() == KeyType.POINTS) {
            if (command.pointsAmount() != null) balanceLimit.requireRedeemable(command.pointsAmount());
            product = KeyProduct.createPointsProduct(command.code(), command.name(), command.pointsAmount());
        } else {
            product = KeyProduct.createPremiumProduct(
                    command.code(),
                    command.name(),
                    command.planId(),
                    command.premiumDays(),
                    command.humanGradingCredits()
            );
        }
        KeyProduct saved = keyProductRepository.save(product);

        return new KeyProductResult(
                saved.getId(),
                saved.getCode(),
                saved.getName(),
                saved.getKeyType(),
                saved.getPointsAmount(),
                saved.getPlanId(),
                saved.getPremiumDays(),
                saved.getHumanGradingCredits(),
                saved.getStatus(),
                saved.getCreatedAt(),
                saved.getUpdatedAt()
        );
    }
}
