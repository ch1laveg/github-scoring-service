package com.githubscoring.scoring;

import com.githubscoring.github.GitHubRepositoryItem;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

class PopularityScorerTest {

    private static final Instant NOW = Instant.parse("2026-07-16T00:00:00Z");
    private static final Clock FIXED_CLOCK = Clock.fixed(NOW, ZoneOffset.UTC);

    private final PopularityScorer scorer = new PopularityScorer(FIXED_CLOCK);

    @Test
    void zeroStarsAndForksProduceZeroScore() {
        GitHubRepositoryItem repo = repo(0, 0, NOW, false);

        assertThat(scorer.score(repo)).isEqualTo(0.0);
    }

    @Test
    void moreStarsIncreaseScore() {
        GitHubRepositoryItem lowStars = repo(10, 0, NOW, false);
        GitHubRepositoryItem highStars = repo(1000, 0, NOW, false);

        assertThat(scorer.score(highStars)).isGreaterThan(scorer.score(lowStars));
    }

    @Test
    void moreForksIncreaseScore() {
        GitHubRepositoryItem lowForks = repo(0, 10, NOW, false);
        GitHubRepositoryItem highForks = repo(0, 1000, NOW, false);

        assertThat(scorer.score(highForks)).isGreaterThan(scorer.score(lowForks));
    }

    @Test
    void moreRecentPushIncreasesScore() {
        GitHubRepositoryItem recentlyPushed = repo(100, 50, NOW.minus(Duration.ofDays(1)), false);
        GitHubRepositoryItem stale = repo(100, 50, NOW.minus(Duration.ofDays(365)), false);

        assertThat(scorer.score(recentlyPushed)).isGreaterThan(scorer.score(stale));
    }

    @Test
    void archivedRepositoryScoresHalfOfOtherwiseIdenticalActiveRepository() {
        GitHubRepositoryItem active = repo(100, 50, NOW, false);
        GitHubRepositoryItem archived = repo(100, 50, NOW, true);

        assertThat(scorer.score(archived)).isEqualTo(scorer.score(active) * 0.5, within(1e-9));
    }

    @Test
    void futurePushedAtIsClampedToZeroDaysSinceLastPush() {
        GitHubRepositoryItem pushedInFuture = repo(100, 50, NOW.plus(Duration.ofDays(10)), false);
        GitHubRepositoryItem pushedNow = repo(100, 50, NOW, false);

        assertThat(scorer.score(pushedInFuture)).isEqualTo(scorer.score(pushedNow), within(1e-9));
    }

    @Test
    void nullPushedAtProducesZeroScore() {
        GitHubRepositoryItem neverPushed = repo(100, 50, null, false);

        assertThat(scorer.score(neverPushed)).isEqualTo(0.0);
    }

    @Test
    void scoreIsDeterministicForSameInputsAndClock() {
        GitHubRepositoryItem repo = repo(500, 200, NOW.minus(Duration.ofDays(30)), false);

        assertThat(scorer.score(repo)).isEqualTo(scorer.score(repo));
    }

    private static GitHubRepositoryItem repo(int stars, int forks, Instant pushedAt, boolean archived) {
        return new GitHubRepositoryItem(
                "repo", "owner/repo", "https://github.com/owner/repo",
                "description", "Java", stars, forks,
                NOW.minus(Duration.ofDays(1000)), pushedAt, archived
        );
    }
}
