package com.githubscoring.application;

import com.githubscoring.api.RepositorySearchResponse;
import com.githubscoring.api.ScoredRepository;
import com.githubscoring.github.GitHubClient;
import com.githubscoring.github.GitHubRepositoryItem;
import com.githubscoring.github.GitHubSearchResponse;
import com.githubscoring.scoring.PopularityScorer;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.util.Comparator;
import java.util.List;

@Service
public class RepositorySearchService {

    private final GitHubClient gitHubClient;
    private final PopularityScorer scorer;

    public RepositorySearchService(GitHubClient gitHubClient, PopularityScorer scorer) {
        this.gitHubClient = gitHubClient;
        this.scorer = scorer;
    }

    public RepositorySearchResponse search(String query, String language, LocalDate createdAfter, int limit) {
        GitHubSearchResponse gitHubResponse = gitHubClient.search(query, language, createdAfter, limit);

        List<ScoredRepository> repositories = gitHubResponse.items().stream()
                .map(item -> new RankedRepository(item, scorer.score(item)))
                .sorted(Comparator.comparingDouble(RankedRepository::score).reversed()
                        .thenComparing(Comparator.comparingInt((RankedRepository r) -> r.item().stars()).reversed())
                        .thenComparing(r -> r.item().fullName()))
                .map(RepositorySearchService::toScoredRepository)
                .toList();

        return new RepositorySearchResponse(repositories, repositories.size(), gitHubResponse.totalCount());
    }

    private static ScoredRepository toScoredRepository(RankedRepository ranked) {
        GitHubRepositoryItem item = ranked.item();
        double roundedScore = Math.round(ranked.score() * 100.0) / 100.0;
        return new ScoredRepository(
                item.name(),
                item.fullName(),
                item.htmlUrl(),
                item.description(),
                item.language(),
                item.stars(),
                item.forks(),
                item.createdAt(),
                item.pushedAt(),
                item.archived(),
                roundedScore
        );
    }

    private record RankedRepository(GitHubRepositoryItem item, double score) {
    }
}
