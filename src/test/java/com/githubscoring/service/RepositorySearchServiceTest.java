package com.githubscoring.service;

import com.githubscoring.api.RepositorySearchResponse;
import com.githubscoring.api.ScoredRepository;
import com.githubscoring.github.GitHubClient;
import com.githubscoring.github.GitHubRepositoryItem;
import com.githubscoring.github.GitHubSearchResponse;
import com.githubscoring.scoring.PopularityScorer;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class RepositorySearchServiceTest {

    private static final Instant NOW = Instant.parse("2026-07-16T00:00:00Z");

    private final GitHubClient gitHubClient = mock(GitHubClient.class);
    private final PopularityScorer scorer = mock(PopularityScorer.class);
    private final RepositorySearchService service = new RepositorySearchService(gitHubClient, scorer);

    @Test
    void sortsResultsByScoreDescending() {
        GitHubRepositoryItem low = repo("low", "owner/low");
        GitHubRepositoryItem high = repo("high", "owner/high");
        when(scorer.score(low)).thenReturn(1.0);
        when(scorer.score(high)).thenReturn(99.0);
        mockGitHubResponse(2, low, high);

        RepositorySearchResponse response = service.search("query", null, null, 30);

        assertThat(response.repositories()).extracting(ScoredRepository::fullName)
                .containsExactly("owner/high", "owner/low");
    }

    @Test
    void tiedScoreBreaksByStarsDescending() {
        GitHubRepositoryItem fewerStars = repo("a", "owner/a", 100);
        GitHubRepositoryItem moreStars = repo("b", "owner/b", 500);
        when(scorer.score(fewerStars)).thenReturn(5.0);
        when(scorer.score(moreStars)).thenReturn(5.0);
        mockGitHubResponse(2, fewerStars, moreStars);

        RepositorySearchResponse response = service.search("query", null, null, 30);

        assertThat(response.repositories()).extracting(ScoredRepository::fullName)
                .containsExactly("owner/b", "owner/a");
    }

    @Test
    void tiedScoreAndStarsBreakByFullNameAscending() {
        GitHubRepositoryItem b = repo("b", "owner/b-repo", 100);
        GitHubRepositoryItem a = repo("a", "owner/a-repo", 100);
        when(scorer.score(b)).thenReturn(5.0);
        when(scorer.score(a)).thenReturn(5.0);
        mockGitHubResponse(2, b, a);

        RepositorySearchResponse response = service.search("query", null, null, 30);

        assertThat(response.repositories()).extracting(ScoredRepository::fullName)
                .containsExactly("owner/a-repo", "owner/b-repo");
    }

    @Test
    void computesResponseMetadataFromGitHubTotalCountAndReturnedItems() {
        GitHubRepositoryItem repo = repo("repo", "owner/repo");
        when(scorer.score(repo)).thenReturn(3.0);
        mockGitHubResponse(12450, repo);

        RepositorySearchResponse response = service.search("query", null, null, 30);

        assertThat(response.returnedCount()).isEqualTo(1);
        assertThat(response.githubTotalCount()).isEqualTo(12450);
    }

    @Test
    void roundsScoreToTwoDecimalPlacesInResponseOnly() {
        GitHubRepositoryItem repo = repo("repo", "owner/repo");
        when(scorer.score(repo)).thenReturn(3.14159);
        mockGitHubResponse(1, repo);

        RepositorySearchResponse response = service.search("query", null, null, 30);

        assertThat(response.repositories().getFirst().score()).isEqualTo(3.14);
    }

    @Test
    void passesSearchParametersThroughToGitHubClient() {
        mockGitHubResponse(0);

        service.search("spring", "java", LocalDate.of(2024, 1, 1), 50);

        verify(gitHubClient).search("spring", "java", LocalDate.of(2024, 1, 1), 50);
    }

    private void mockGitHubResponse(long totalCount, GitHubRepositoryItem... items) {
        when(gitHubClient.search(any(), any(), any(), anyInt()))
                .thenReturn(new GitHubSearchResponse(totalCount, List.of(items)));
    }

    private static GitHubRepositoryItem repo(String name, String fullName) {
        return repo(name, fullName, 100);
    }

    private static GitHubRepositoryItem repo(String name, String fullName, int stars) {
        return new GitHubRepositoryItem(
                name, fullName, "https://github.com/" + fullName,
                "description", "Java", stars, 0, NOW, NOW, false
        );
    }
}
