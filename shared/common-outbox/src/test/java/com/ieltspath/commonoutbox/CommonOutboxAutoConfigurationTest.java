package com.ieltspath.commonoutbox;

import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

class CommonOutboxAutoConfigurationTest {
    private final ApplicationContextRunner runner = new ApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(CommonOutboxAutoConfiguration.class))
            .withBean(MeterRegistry.class, SimpleMeterRegistry::new);

    private ApplicationContextRunner withStoreAndPublisher() {
        return runner.withBean(OutboxStore.class, () -> mock(OutboxStore.class))
                .withBean(OutboxPublisher.class, () -> mock(OutboxPublisher.class));
    }

    @Test
    void aServiceWithAStoreAndAPublisherGetsTheRelayTheTimerAndThePurge() {
        withStoreAndPublisher().run(context -> {
            assertThat(context).hasSingleBean(OutboxRelay.class);
            assertThat(context).hasSingleBean(OutboxRelayScheduler.class);
            assertThat(context).hasSingleBean(OutboxPurgeJob.class);
        });
    }

    @Test
    void withoutAStoreNothingIsRegistered() {
        runner.withBean(OutboxPublisher.class, () -> mock(OutboxPublisher.class)).run(context -> {
            assertThat(context).doesNotHaveBean(OutboxRelay.class);
            assertThat(context).doesNotHaveBean(OutboxPurgeJob.class);
        });
    }

    @Test
    void theTimerCanBeSwitchedOffAndTheRelayStaysAvailableToCallers() {
        withStoreAndPublisher().withPropertyValues("app.outbox.relay.enabled=false").run(context -> {
            assertThat(context).hasSingleBean(OutboxRelay.class);
            assertThat(context).doesNotHaveBean(OutboxRelayScheduler.class);
        });
    }

    @Test
    void settingsDefaultToTheSharedPolicy() {
        withStoreAndPublisher().run(context -> {
            OutboxProperties properties = context.getBean(OutboxProperties.class);
            assertThat(properties.relay().maxAttempts()).isEqualTo(12);
            assertThat(properties.relay().batchSize()).isEqualTo(50);
            assertThat(properties.relay().pollInterval()).isEqualTo(Duration.ofSeconds(2));
            assertThat(properties.relay().lease()).isEqualTo(Duration.ofSeconds(60));
            assertThat(properties.relay().confirmTimeout()).isEqualTo(Duration.ofSeconds(5));
            assertThat(properties.purge().retentionDays()).isEqualTo(30);
            assertThat(properties.purge().batchSize()).isEqualTo(1000);
        });
    }

    @Test
    void aServiceCanOverrideTheSettings() {
        withStoreAndPublisher().withPropertyValues("app.outbox.relay.max-attempts=20", "app.outbox.purge.retention-days=7")
                .run(context -> {
                    OutboxProperties properties = context.getBean(OutboxProperties.class);
                    assertThat(properties.relay().maxAttempts()).isEqualTo(20);
                    assertThat(properties.purge().retentionDays()).isEqualTo(7);
                });
    }

    @Test
    void aRetentionBelowTwoDaysIsRefused() {
        withStoreAndPublisher().withPropertyValues("app.outbox.purge.retention-days=1")
                .run(context -> assertThat(context).hasFailed());
    }
}
