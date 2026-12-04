package com.ahtracker.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

import java.net.http.HttpClient;
import java.time.Clock;
import java.time.Duration;

@Configuration
public class HttpClientConfig {

    /**
     * Explicit timeouts: the JDK default read timeout is "forever", and a hung
     * upstream call would block the (future) scheduler thread indefinitely.
     * The read timeout is generous because the commodities payload is large.
     */
    @Bean
    RestClient battleNetRestClient(RestClient.Builder builder) {
        HttpClient httpClient = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(10))
                .build();
        JdkClientHttpRequestFactory factory = new JdkClientHttpRequestFactory(httpClient);
        factory.setReadTimeout(Duration.ofSeconds(60));
        return builder.requestFactory(factory).build();
    }

    /** Injected instead of calling Instant.now() directly, so token expiry is testable. */
    @Bean
    Clock clock() {
        return Clock.systemUTC();
    }
}
