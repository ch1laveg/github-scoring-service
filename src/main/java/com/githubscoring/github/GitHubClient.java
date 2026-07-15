package com.githubscoring.github;

import org.springframework.http.HttpStatusCode;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import java.time.LocalDate;

@Component
public class GitHubClient {

    private final RestClient restClient;

    public GitHubClient(RestClient gitHubRestClient) {
        this.restClient = gitHubRestClient;
    }

    public GitHubSearchResponse search(String query, String language, LocalDate createdAfter, int limit) {
        String q = buildQuery(query, language, createdAfter);
        return restClient.get()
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
                // GitHub reports both primary and secondary rate limits as 403; some endpoints use 429.
                // A 403 could in principle also mean "forbidden" for another reason, but the search
                // endpoint requires no auth for public repos, so in practice 403 here means rate-limited.
                .onStatus(status -> status.value() == 403 || status.value() == 429, (req, res) -> {
                    throw new GitHubClientException(GitHubClientException.Reason.RATE_LIMITED,
                            "GitHub API rate limit exceeded");
                })
                .onStatus(HttpStatusCode::isError, (req, res) -> {
                    throw new GitHubClientException(GitHubClientException.Reason.UPSTREAM_ERROR,
                            "GitHub API request failed with status " + res.getStatusCode());
                })
                .body(GitHubSearchResponse.class);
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
