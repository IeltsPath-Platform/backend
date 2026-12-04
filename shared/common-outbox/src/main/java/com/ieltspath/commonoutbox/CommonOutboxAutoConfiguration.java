package com.ieltspath.commonoutbox;

import com.ieltspath.commonobservability.OutboxTraceContext;
import io.micrometer.core.instrument.MeterRegistry;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;

/**
 * Relay, timer and purge for a service that declares an {@link OutboxStore} and an {@link OutboxPublisher}. The service
 * owns its table and its routing; the service must have scheduling enabled.
 */
@AutoConfiguration
@EnableConfigurationProperties(OutboxProperties.class)
@ConditionalOnBean({OutboxStore.class, OutboxPublisher.class})
public class CommonOutboxAutoConfiguration {

    @Bean
    @ConditionalOnMissingBean
    OutboxRelay outboxRelay(OutboxStore store, OutboxPublisher publisher, MeterRegistry meters,
                            ObjectProvider<OutboxTraceContext> traceContext, OutboxProperties properties,
                            @Value("${spring.application.name:unknown}") String applicationName) {
        OutboxProperties.Relay relay = properties.relay();
        return new OutboxRelay(store, publisher, meters, traceContext.getIfAvailable(), service(properties, applicationName),
                relay.batchSize(), relay.maxAttempts(), relay.lease());
    }

    @Bean
    @ConditionalOnMissingBean
    @ConditionalOnProperty(name = "app.outbox.relay.enabled", havingValue = "true", matchIfMissing = true)
    OutboxRelayScheduler outboxRelayScheduler(OutboxRelay relay) {
        return new OutboxRelayScheduler(relay);
    }

    @Bean
    @ConditionalOnMissingBean
    OutboxPurgeJob outboxPurgeJob(OutboxStore store, MeterRegistry meters, OutboxProperties properties,
                                  @Value("${spring.application.name:unknown}") String applicationName) {
        return new OutboxPurgeJob(store, meters, service(properties, applicationName), properties.purge());
    }

    private static String service(OutboxProperties properties, String applicationName) {
        if (properties.service() != null && !properties.service().isBlank()) return properties.service();
        return applicationName.endsWith("-service")
                ? applicationName.substring(0, applicationName.length() - "-service".length()) : applicationName;
    }
}
