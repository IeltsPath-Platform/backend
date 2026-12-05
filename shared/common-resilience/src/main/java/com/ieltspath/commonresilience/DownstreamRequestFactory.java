package com.ieltspath.commonresilience;

import org.springframework.http.client.SimpleClientHttpRequestFactory;

import java.time.Duration;

/**
 * Builds the request factory every service uses for calls to another service, so the connect timeout is written once.
 *
 * <p>The connect timeout is fixed. The read timeout is chosen by the caller: {@link #DEFAULT_READ_TIMEOUT} unless the
 * endpoint is known to answer faster and a slow answer should fail sooner.
 */
public final class DownstreamRequestFactory {
    public static final Duration CONNECT_TIMEOUT = Duration.ofSeconds(2);
    public static final Duration DEFAULT_READ_TIMEOUT = Duration.ofSeconds(5);

    private DownstreamRequestFactory() {
    }

    /** A factory with the shared connect timeout and {@link #DEFAULT_READ_TIMEOUT}. */
    public static SimpleClientHttpRequestFactory create() {
        return create(DEFAULT_READ_TIMEOUT);
    }

    /** A factory with the shared connect timeout and the given read timeout. */
    public static SimpleClientHttpRequestFactory create(Duration readTimeout) {
        var factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(CONNECT_TIMEOUT);
        factory.setReadTimeout(readTimeout);
        return factory;
    }
}
