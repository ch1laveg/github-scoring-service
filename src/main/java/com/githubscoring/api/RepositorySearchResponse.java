package com.githubscoring.api;

import java.util.List;

public record RepositorySearchResponse(
        List<ScoredRepository> repositories,
        int returnedCount,
        long githubTotalCount
) {
}
