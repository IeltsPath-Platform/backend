package com.ieltspath.community.api.controller;

import com.ieltspath.commonsecurity.authorization.LearnerOnly;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class CommunityControllerAuthorizationTest {
    @Test
    void communityFeaturesAreForLearnersOnly() {
        assertThat(CommunityController.class.getAnnotation(LearnerOnly.class)).isNotNull();
        assertThat(RetiredCommunityController.class.getAnnotation(LearnerOnly.class)).isNotNull();
    }
}