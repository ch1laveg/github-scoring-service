package com.githubscoring.github;

import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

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
}
