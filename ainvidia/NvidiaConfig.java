package com.example.back_end.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.reactive.function.client.ExchangeStrategies;
import org.springframework.web.reactive.function.client.WebClient;

import java.time.Duration;

@Configuration
public class NvidiaConfig {

    private final NvidiaProperties props;

    public NvidiaConfig(NvidiaProperties props) {
        this.props = props;
    }

    /**
     * Shared WebClient for all NVIDIA API calls.
     * Buffer size increased to 10 MB to handle large base64 image payloads.
     */
    @Bean("nvidiaWebClient")
    public WebClient nvidiaWebClient() {
        ExchangeStrategies strategies = ExchangeStrategies.builder()
                .codecs(config -> config.defaultCodecs()
                        .maxInMemorySize(10 * 1024 * 1024)) // 10 MB
                .build();

        return WebClient.builder()
                .exchangeStrategies(strategies)
                .defaultHeader("Authorization", "Bearer " + props.getApiKey())
                .defaultHeader("Content-Type", "application/json")
                .defaultHeader("Accept", "application/json")
                .build();
    }
}
