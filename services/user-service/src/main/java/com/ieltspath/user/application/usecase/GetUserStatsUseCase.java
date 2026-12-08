package com.ieltspath.user.application.usecase;

import com.ieltspath.user.application.result.UserStatsResult;
import com.ieltspath.user.domain.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class GetUserStatsUseCase {
    private final UserRepository userRepository;

    @Transactional(readOnly = true)
    public UserStatsResult execute() {
        var byStatus = userRepository.countByStatus();
        long total = byStatus.values().stream().mapToLong(Long::longValue).sum();
        return new UserStatsResult(total, byStatus, userRepository.countByRole());
    }
}
