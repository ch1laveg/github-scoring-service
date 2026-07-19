package com.githubscoring.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

import java.time.Duration;

@Configuration
public class GitHubClientConfig {

    @Bean
    RestClient gitHubRestClient(@Value("${github.api.base-url}") String baseUrl,
                                @Value("${GITHUB_TOKEN:}") String token,
                                @Value("${github.connect-timeout:2s}") Duration connectTimeout,
                                @Value("${github.read-timeout:5s}") Duration readTimeout) {
        RestClient.Builder builder = RestClient.builder().requestFactory(requestFactory(connectTimeout, readTimeout));
        return configure(builder, baseUrl, token).build();
    }

    static RestClient.Builder configure(RestClient.Builder builder, String baseUrl, String token) {
        builder.baseUrl(baseUrl)
                .defaultHeader("Accept", "application/vnd.github+json")
                .defaultHeader("X-GitHub-Api-Version", "2022-11-28");
        if (!token.isBlank()) {
            builder.defaultHeader("Authorization", "Bearer " + token);
        }
        return builder;
    }

    static SimpleClientHttpRequestFactory requestFactory(Duration connectTimeout, Duration readTimeout) {
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout((int) connectTimeout.toMillis());
        factory.setReadTimeout((int) readTimeout.toMillis());
        return factory;
    }
}
