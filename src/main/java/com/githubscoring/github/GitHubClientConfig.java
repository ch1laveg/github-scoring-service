package com.githubscoring.github;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.client.RestClient;

@Configuration
public class GitHubClientConfig {

    @Bean
    RestClient gitHubRestClient(@Value("${github.api.base-url}") String baseUrl,
                                @Value("${GITHUB_TOKEN:}") String token) {
        return configure(RestClient.builder(), baseUrl, token).build();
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
}
