package com.githubscoring.github;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.test.web.client.RequestMatcher;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.RestClient;
import org.springframework.web.util.UriComponentsBuilder;

import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

class GitHubClientTest {

    private static final String BASE_URL = "https://api.github.com";
    private static final String EMPTY_SEARCH_RESPONSE = "{\"total_count\":0,\"items\":[]}";

    private MockRestServiceServer server;
    private GitHubClient client;

    @BeforeEach
    void setUp() {
        RestClient.Builder builder = RestClient.builder().baseUrl(BASE_URL);
        server = MockRestServiceServer.bindTo(builder).build();
        client = new GitHubClient(builder.build());
    }

    @Test
    void includesLanguageQualifierWhenProvided() {
        expectQuery("spring language:java", 30);

        client.search("spring", "java", null, 30);

        server.verify();
    }

    @Test
    void omitsLanguageQualifierWhenNotProvided() {
        expectQuery("spring", 30);

        client.search("spring", null, null, 30);

        server.verify();
    }

    @Test
    void includesCreatedAfterQualifierWhenProvided() {
        expectQuery("spring created:>=2024-01-01", 30);

        client.search("spring", null, LocalDate.of(2024, 1, 1), 30);

        server.verify();
    }

    @Test
    void omitsCreatedAfterQualifierWhenNotProvided() {
        expectQuery("spring", 30);

        client.search("spring", null, null, 30);

        server.verify();
    }

    @Test
    void mapsLimitToPerPage() {
        expectQuery("spring", 75);

        client.search("spring", null, null, 75);

        server.verify();
    }

    @Test
    void urlEncodesSpecialCharactersInQuery() {
        server.expect(request -> {
            String rawQuery = request.getURI().getRawQuery();
            assertThat(rawQuery).doesNotContain(" ").doesNotContain(">");
        }).andRespond(withSuccess(EMPTY_SEARCH_RESPONSE, MediaType.APPLICATION_JSON));

        client.search("spring boot", null, LocalDate.of(2024, 1, 1), 30);

        server.verify();
    }

    @Test
    void mapsSuccessfulResponseBody() {
        String json = """
                {
                  "total_count": 1,
                  "items": [
                    {
                      "name": "spring-boot",
                      "full_name": "spring-projects/spring-boot",
                      "html_url": "https://github.com/spring-projects/spring-boot",
                      "description": "Spring Boot",
                      "language": "Java",
                      "stargazers_count": 75000,
                      "forks_count": 41000,
                      "created_at": "2012-10-19T15:02:57Z",
                      "pushed_at": "2026-07-14T09:00:00Z",
                      "archived": false
                    }
                  ]
                }
                """;
        server.expect(request -> {
        }).andRespond(withSuccess(json, MediaType.APPLICATION_JSON));

        GitHubSearchResponse response = client.search("spring", null, null, 30);

        assertThat(response.totalCount()).isEqualTo(1);
        assertThat(response.items()).hasSize(1);
        GitHubRepositoryItem item = response.items().getFirst();
        assertThat(item.name()).isEqualTo("spring-boot");
        assertThat(item.fullName()).isEqualTo("spring-projects/spring-boot");
        assertThat(item.htmlUrl()).isEqualTo("https://github.com/spring-projects/spring-boot");
        assertThat(item.stars()).isEqualTo(75000);
        assertThat(item.forks()).isEqualTo(41000);
        assertThat(item.createdAt()).isEqualTo(Instant.parse("2012-10-19T15:02:57Z"));
        assertThat(item.pushedAt()).isEqualTo(Instant.parse("2026-07-14T09:00:00Z"));
        assertThat(item.archived()).isFalse();
    }

    @Test
    void mapsBadQueryStatusToBadQueryException() {
        server.expect(request -> {
        }).andRespond(withStatus(HttpStatus.UNPROCESSABLE_ENTITY));

        assertThatThrownBy(() -> client.search("spring", null, null, 30))
                .isInstanceOf(GitHubClientException.class)
                .extracting(ex -> ((GitHubClientException) ex).reason())
                .isEqualTo(GitHubClientException.Reason.BAD_QUERY);
    }

    @Test
    void maps429ToRateLimitedException() {
        server.expect(request -> {
        }).andRespond(withStatus(HttpStatus.TOO_MANY_REQUESTS));

        assertThatThrownBy(() -> client.search("spring", null, null, 30))
                .isInstanceOf(GitHubClientException.class)
                .extracting(ex -> ((GitHubClientException) ex).reason())
                .isEqualTo(GitHubClientException.Reason.RATE_LIMITED);
    }

    @Test
    void maps403WithRateLimitRemainingHeaderZeroToRateLimitedException() {
        HttpHeaders headers = new HttpHeaders();
        headers.add("X-RateLimit-Remaining", "0");
        server.expect(request -> {
        }).andRespond(withStatus(HttpStatus.FORBIDDEN).headers(headers));

        assertThatThrownBy(() -> client.search("spring", null, null, 30))
                .isInstanceOf(GitHubClientException.class)
                .extracting(ex -> ((GitHubClientException) ex).reason())
                .isEqualTo(GitHubClientException.Reason.RATE_LIMITED);
    }

    @Test
    void maps403WithoutRateLimitHeaderToUpstreamErrorException() {
        server.expect(request -> {
        }).andRespond(withStatus(HttpStatus.FORBIDDEN));

        assertThatThrownBy(() -> client.search("spring", null, null, 30))
                .isInstanceOf(GitHubClientException.class)
                .extracting(ex -> ((GitHubClientException) ex).reason())
                .isEqualTo(GitHubClientException.Reason.UPSTREAM_ERROR);
    }

    @Test
    void mapsServerErrorStatusToUpstreamErrorException() {
        server.expect(request -> {
        }).andRespond(withStatus(HttpStatus.INTERNAL_SERVER_ERROR));

        assertThatThrownBy(() -> client.search("spring", null, null, 30))
                .isInstanceOf(GitHubClientException.class)
                .extracting(ex -> ((GitHubClientException) ex).reason())
                .isEqualTo(GitHubClientException.Reason.UPSTREAM_ERROR);
    }

    @Test
    void nullResponseBodyThrowsUpstreamErrorException() {
        server.expect(request -> {
        }).andRespond(withSuccess("null", MediaType.APPLICATION_JSON));

        assertThatThrownBy(() -> client.search("spring", null, null, 30))
                .isInstanceOf(GitHubClientException.class)
                .extracting(ex -> ((GitHubClientException) ex).reason())
                .isEqualTo(GitHubClientException.Reason.UPSTREAM_ERROR);
    }

    @Test
    void missingItemsFieldThrowsUpstreamErrorException() {
        server.expect(request -> {
        }).andRespond(withSuccess("{\"total_count\":0}", MediaType.APPLICATION_JSON));

        assertThatThrownBy(() -> client.search("spring", null, null, 30))
                .isInstanceOf(GitHubClientException.class)
                .extracting(ex -> ((GitHubClientException) ex).reason())
                .isEqualTo(GitHubClientException.Reason.UPSTREAM_ERROR);
    }

    private void expectQuery(String expectedDecodedQuery, int expectedLimit) {
        RequestMatcher matcher = request -> {
            MultiValueMap<String, String> params = UriComponentsBuilder.fromUri(request.getURI())
                    .build()
                    .getQueryParams();
            assertThat(decode(params.getFirst("q"))).isEqualTo(expectedDecodedQuery);
            assertThat(params.getFirst("sort")).isEqualTo("stars");
            assertThat(params.getFirst("order")).isEqualTo("desc");
            assertThat(params.getFirst("page")).isEqualTo("1");
            assertThat(params.getFirst("per_page")).isEqualTo(String.valueOf(expectedLimit));
            assertThat(request.getURI().getPath()).isEqualTo("/search/repositories");
        };
        server.expect(matcher).andRespond(withSuccess(EMPTY_SEARCH_RESPONSE, MediaType.APPLICATION_JSON));
    }

    private static String decode(String value) {
        return URLDecoder.decode(value, StandardCharsets.UTF_8);
    }
}
