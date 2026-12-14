package com.ieltspath.apigateway;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.config.YamlPropertiesFactoryBean;
import org.springframework.core.io.FileSystemResource;

import java.nio.file.Path;

import static org.assertj.core.api.Assertions.assertThat;

class RedisTimeoutConfigTest {
    @ParameterizedTest
    @CsvSource({"api-gateway,GATEWAY", "user-service,USER"})
    void limitsRedisCommandAndConnectionWaitsWithServiceSpecificOverrides(String service, String prefix) {
        var yaml = new YamlPropertiesFactoryBean();
        yaml.setResources(new FileSystemResource(Path.of("..", "config-server", "config-repo", service + ".yaml")));
        var properties = yaml.getObject();

        assertThat(properties.getProperty("spring.data.redis.timeout")).isEqualTo("${" + prefix + "_REDIS_TIMEOUT:500ms}");
        assertThat(properties.getProperty("spring.data.redis.connect-timeout")).isEqualTo("${" + prefix + "_REDIS_CONNECT_TIMEOUT:500ms}");
    }
}
