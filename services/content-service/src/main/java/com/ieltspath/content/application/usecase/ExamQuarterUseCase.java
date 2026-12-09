package com.ieltspath.content.application.usecase;

import com.ieltspath.content.application.port.ExamQuarterStore;
import com.ieltspath.content.domain.exception.ContentPackageNotFoundException;
import com.ieltspath.content.domain.exception.InvalidContentStateException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;
import java.util.regex.Pattern;

/** The content author sets which quarter a mock test belongs to; it may change after publication, being only a label. */
@Service
public class ExamQuarterUseCase {
    private static final Pattern QUARTER = Pattern.compile("20\\d{2}-Q[1-4]");

    private final ExamQuarterStore store;

    public ExamQuarterUseCase(ExamQuarterStore store) {
        this.store = store;
    }

    @Transactional(readOnly = true)
    public String get(UUID packageId) {
        return require(packageId).examQuarter();
    }

    /** A null or blank quarter takes the label off. */
    @Transactional
    public String set(UUID packageId, String examQuarter) {
        if (!"MOCK_TEST".equals(require(packageId).packageType())) {
            throw new InvalidContentStateException("Chỉ đề thi thử mới được gắn quý.");
        }
        String quarter = examQuarter == null || examQuarter.isBlank() ? null : examQuarter.trim();
        if (quarter != null && !QUARTER.matcher(quarter).matches()) {
            throw new InvalidContentStateException("Quý phải có dạng năm và quý, ví dụ 2026-Q4.");
        }
        store.save(packageId, quarter);
        return quarter;
    }

    private ExamQuarterStore.Entry require(UUID packageId) {
        return store.find(packageId).orElseThrow(() -> new ContentPackageNotFoundException(packageId));
    }
}