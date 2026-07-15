package com.githubscoring.api;

import java.time.Instant;

public record ScoredRepository(
        String name,
        String fullName,
        String url,
        String description,
        String language,
        int stars,
        int forks,
        Instant createdAt,
        Instant pushedAt,
        boolean archived,
        double score
) {
}
