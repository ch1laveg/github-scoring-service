package com.githubscoring.github;

import org.springframework.http.HttpStatusCode;
import org.springframework.http.client.ClientHttpResponse;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import java.io.IOException;
import java.time.LocalDate;

@Component
public class GitHubClient {

    private final RestClient restClient;

    public GitHubClient(RestClient gitHubRestClient) {
        this.restClient = gitHubRestClient;
    }

    public GitHubSearchResponse search(String query, String language, LocalDate createdAfter, int limit) {
        String q = buildQuery(query, language, createdAfter);
        GitHubSearchResponse response = restClient.get()
                .uri(uriBuilder -> uriBuilder
                        .path("/search/repositories")
                        .queryParam("q", q)
                        .queryParam("sort", "stars")
                        .queryParam("order", "desc")
                        .queryParam("page", 1)
                        .queryParam("per_page", limit)
                        .build())
                .retrieve()
                .onStatus(status -> status.value() == 422, (req, res) -> {
                    throw new GitHubClientException(GitHubClientException.Reason.BAD_QUERY,
                            "GitHub rejected the search query");
                })
                .onStatus(status -> status.value() == 403 || status.value() == 429, (req, res) -> {
                    if (isRateLimited(res)) {
                        throw new GitHubClientException(GitHubClientException.Reason.RATE_LIMITED,
                                "GitHub API rate limit exceeded");
                    }
                    throw new GitHubClientException(GitHubClientException.Reason.UPSTREAM_ERROR,
                            "GitHub API request failed with status " + res.getStatusCode());
                })
                .onStatus(HttpStatusCode::isError, (req, res) -> {
                    throw new GitHubClientException(GitHubClientException.Reason.UPSTREAM_ERROR,
                            "GitHub API request failed with status " + res.getStatusCode());
                })
                .body(GitHubSearchResponse.class);

        if (response == null || response.items() == null) {
            throw new GitHubClientException(GitHubClientException.Reason.UPSTREAM_ERROR,
                    "GitHub API returned an empty or malformed response");
        }
        return response;
    }

    // 429 always means rate-limited. GitHub also reports rate limiting as 403 (primary and
    // secondary limits), but 403 can also mean "forbidden" for an unrelated reason; the
    // X-RateLimit-Remaining header disambiguates the two.
    private static boolean isRateLimited(ClientHttpResponse res) throws IOException {
        if (res.getStatusCode().value() == 429) {
            return true;
        }
        return "0".equals(res.getHeaders().getFirst("X-RateLimit-Remaining"));
    }

    private String buildQuery(String query, String language, LocalDate createdAfter) {
        StringBuilder q = new StringBuilder(query);
        if (language != null && !language.isBlank()) {
            q.append(" language:").append(language);
        }
        if (createdAfter != null) {
            q.append(" created:>=").append(createdAfter);
        }
        return q.toString();
    }
}
