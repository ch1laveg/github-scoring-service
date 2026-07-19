package com.githubscoring.config;

import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.headerDoesNotExist;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

class GitHubClientConfigTest {

    private static final String BASE_URL = "https://api.github.com";

    @Test
    void addsAuthorizationHeaderWhenTokenProvided() {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        RestClient restClient = GitHubClientConfig.configure(builder, BASE_URL, "secret-token").build();

        server.expect(header("Authorization", "Bearer secret-token"))
                .andRespond(withSuccess("{}", MediaType.APPLICATION_JSON));

        restClient.get().uri("/anything").retrieve().toBodilessEntity();

        server.verify();
    }

    @Test
    void omitsAuthorizationHeaderWhenTokenBlank() {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        RestClient restClient = GitHubClientConfig.configure(builder, BASE_URL, "").build();

        server.expect(headerDoesNotExist("Authorization"))
                .andRespond(withSuccess("{}", MediaType.APPLICATION_JSON));

        restClient.get().uri("/anything").retrieve().toBodilessEntity();

        server.verify();
    }

    @Test
    void appliesConnectAndReadTimeoutsToRequestFactory() {
        SimpleClientHttpRequestFactory factory =
                GitHubClientConfig.requestFactory(Duration.ofSeconds(2), Duration.ofSeconds(5));

        assertThat(factory).extracting("connectTimeout").isEqualTo(2000);
        assertThat(factory).extracting("readTimeout").isEqualTo(5000);
    }
}
