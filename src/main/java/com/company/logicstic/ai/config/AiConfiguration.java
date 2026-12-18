package com.company.logicstic.ai.config;

import java.time.Duration;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

/**
 * AI wiring. JSON goes through the application's Spring-managed Jackson 3 {@code ObjectMapper};
 * this class no longer defines a separate Jackson 2 mapper.
 */
@Configuration
@EnableConfigurationProperties(AiProperties.class)
public class AiConfiguration {

    /**
     * Builder for the dispatch routing (OSRM) client. Connect and read timeouts are bounded so a slow
     * routing service cannot hold a dispatch request (or a pooled connection) indefinitely.
     */
    @Bean
    public RestClient.Builder aiDispatchRestClientBuilder(
            @Value("${ai.dispatch.routing.timeout:5s}") Duration timeout) {
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(timeout);
        factory.setReadTimeout(timeout);
        return RestClient.builder().requestFactory(factory);
    }
}
