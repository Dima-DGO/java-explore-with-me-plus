package ru.practicum.stats.client;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.context.annotation.Bean;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.web.client.RestTemplate;

@AutoConfiguration
public class StatsClientConfig {

    @Bean
    @ConditionalOnMissingBean
    public StatsClient statsClient(
            @Value("${stats.server.url:http://localhost:9090}") String serverUrl,
            @Value("${stats.server.connect-timeout-ms:2000}") int connectTimeoutMs,
            @Value("${stats.server.read-timeout-ms:5000}") int readTimeoutMs) {
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(connectTimeoutMs);
        factory.setReadTimeout(readTimeoutMs);
        return new StatsClientImpl(new RestTemplate(factory), serverUrl);
    }
}
