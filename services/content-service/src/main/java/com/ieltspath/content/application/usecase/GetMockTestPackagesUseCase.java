package com.ieltspath.content.application.usecase;

import com.ieltspath.content.application.port.LearningContentReader;
import com.ieltspath.content.application.result.MockPackageResult;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
@Transactional(readOnly = true)
public class GetMockTestPackagesUseCase {
    private final LearningContentReader reader;

    public GetMockTestPackagesUseCase(LearningContentReader reader) {
        this.reader = reader;
    }

    public List<MockPackageResult> execute() {
        return reader.mockTestPackages();
    }
}
