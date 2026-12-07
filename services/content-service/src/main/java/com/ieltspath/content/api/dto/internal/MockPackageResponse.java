package com.ieltspath.content.api.dto.internal;

import com.ieltspath.content.application.result.MockPackageResult;

import java.util.UUID;

public record MockPackageResponse(UUID packageId, UUID packageVersionId, String code, String title, boolean premiumOnly,
                                  String examQuarter) {
    public static MockPackageResponse from(MockPackageResult result) {
        return new MockPackageResponse(result.packageId(), result.packageVersionId(), result.code(), result.title(),
                result.premiumOnly(), result.examQuarter());
    }
}
