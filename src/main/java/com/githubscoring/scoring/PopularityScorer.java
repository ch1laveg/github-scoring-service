package com.githubscoring.scoring;

import com.githubscoring.github.GitHubRepositoryItem;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;

@Component
public class PopularityScorer {

    private static final double STAR_WEIGHT = 2.0;
    private static final double FORK_WEIGHT = 1.0;
    private static final double FRESHNESS_HALF_LIFE_DAYS = 90.0;
    private static final double ARCHIVED_PENALTY = 0.5;

    private final Clock clock;

    public PopularityScorer(Clock clock) {
        this.clock = clock;
    }

    public double score(GitHubRepositoryItem repository) {
        double engagement = STAR_WEIGHT * Math.log(repository.stars() + 1)
                + FORK_WEIGHT * Math.log(repository.forks() + 1);

        long daysSinceLastPush = Math.max(0, Duration.between(repository.pushedAt(), Instant.now(clock)).toDays());
        double freshness = FRESHNESS_HALF_LIFE_DAYS / (FRESHNESS_HALF_LIFE_DAYS + daysSinceLastPush);

        double archivedFactor = repository.archived() ? ARCHIVED_PENALTY : 1.0;

        return engagement * freshness * archivedFactor;
    }
}
