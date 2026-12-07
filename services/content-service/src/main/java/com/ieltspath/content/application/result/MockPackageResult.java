package com.ieltspath.content.application.result;

import java.util.UUID;

/** A published mock exam. {@code premiumOnly} is true when the package carries a required feature (Premium-tagged). */
public record MockPackageResult(UUID packageId, UUID packageVersionId, String code, String title, boolean premiumOnly,
                                String examQuarter) {
    public MockPackageResult(UUID packageId, UUID packageVersionId, String code, String title, boolean premiumOnly) {
        this(packageId, packageVersionId, code, title, premiumOnly, null);
    }
}
