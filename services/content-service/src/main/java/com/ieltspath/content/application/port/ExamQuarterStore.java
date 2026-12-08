package com.ieltspath.content.application.port;

import java.util.Optional;
import java.util.UUID;

/** The quarter of a mock test, kept beside the package: nothing else about the package depends on it. */
public interface ExamQuarterStore {
    /** Empty when there is no such package. */
    Optional<Entry> find(UUID packageId);

    void save(UUID packageId, String examQuarter);

    record Entry(String packageType, String examQuarter) {}
}