# GitHub Scoring Service

Searches public GitHub repositories via the GitHub REST Search API and ranks them by a
locally computed popularity score.

## Running

Requires JDK 25. The Maven Wrapper is included, so no local Maven install is needed.

```
./mvnw spring-boot:run
```

On Windows: `mvnw.cmd spring-boot:run`. The service starts on port 8080.

### GitHub token (optional)

```
export GITHUB_TOKEN=ghp_xxx
```

Unauthenticated requests share GitHub's public rate limit for the Search API (10 requests/min).
Setting `GITHUB_TOKEN` raises that to 30 requests/min. The service works without it.

### Outbound request timeouts

The outbound call to GitHub uses a 2s connect / 5s read timeout by default, so a slow or hanging
GitHub response can't block a request thread indefinitely. Configurable via `github.connect-timeout`
/ `github.read-timeout` (Spring `Duration` syntax, e.g. `2s`, `500ms`).

## API

```
GET /api/repositories/search?query={text}&language={lang}&createdAfter={yyyy-MM-dd}&limit={n}
```

Full contract: [`openapi.yaml`](openapi.yaml).

| param | required | notes |
|---|---|---|
| `query` | yes | non-blank free-text search term |
| `language` | no | GitHub `language:` qualifier; non-blank if provided |
| `createdAfter` | no | ISO date; GitHub `created:>=DATE` qualifier |
| `limit` | no | 1–100, default 30; maps to GitHub's `per_page` |

```
curl "localhost:8080/api/repositories/search?query=spring&language=java&createdAfter=2024-01-01&limit=10"
```

```json
{
  "repositories": [
    {
      "name": "spring-boot",
      "fullName": "spring-projects/spring-boot",
      "url": "https://github.com/spring-projects/spring-boot",
      "description": "...",
      "language": "Java",
      "stars": 75000,
      "forks": 41000,
      "createdAt": "2012-10-19T15:02:57Z",
      "pushedAt": "2026-07-14T09:00:00Z",
      "archived": false,
      "score": 18.42
    }
  ],
  "returnedCount": 10,
  "githubTotalCount": 12450
}
```

Errors are returned as `{ "status": <int>, "message": "<text>" }`:

| status | cause |
|---|---|
| 400 | invalid request parameters, or GitHub rejected the constructed query |
| 429 | GitHub API rate limit exceeded |
| 502 | GitHub API call failed unexpectedly |

GitHub reports rate limiting as `429`, but also as `403` (both primary and secondary limits) -
and `403` can also mean an unrelated "forbidden". A `403` is only mapped to 429 here if the
`X-RateLimit-Remaining: 0` response header is present; otherwise it's treated as a 502. A missing
or malformed response body (unexpected empty payload, absent `items`) is also mapped to a 502
rather than failing with a null-pointer exception.

**The response is not a globally exhaustive ranking.** Exactly one GitHub Search API call is
made per request (`sort=stars&order=desc&page=1&per_page=<limit>`); the score is computed only
over that bounded candidate set, not over every repository matching the query.

## Scoring

```
engagement  = 2.0 * ln(stars + 1) + 1.0 * ln(forks + 1)
freshness   = 90.0 / (90.0 + daysSinceLastPush)
archived    = archived ? 0.5 : 1.0

score = engagement * freshness * archived
```

- **Log scaling** on stars/forks - linear would let a handful of mega-popular repos dominate the
  ranking regardless of everything else; log keeps differences meaningful across orders of magnitude.
- **Stars weighted 2x forks** - stars are the primary broad popularity signal, forks indicate
  deeper engagement and get a lower but meaningful weight.
- **Freshness uses `pushed_at`**, not `updated_at` - `pushed_at` reflects actual code activity,
  while `updated_at` also changes on metadata edits (stars, issues, etc.). It decays smoothly
  (90-day half-life) rather than a hard stale/not-stale cutoff, and future timestamps (clock skew
  or bad data) are clamped to 0 days instead of inflating the score above 1.0. Repositories with no
  commits (`pushed_at: null`, e.g. brand-new empty repos) get freshness `0` rather than an NPE.
- **Archived repositories** stay visible but are penalized 50%, not excluded - they can still be
  historically relevant.
- No repository-age term - removed after review; age didn't add signal beyond what
  stars/forks/freshness already capture.
- All constants live as named fields in `PopularityScorer` and are product assumptions, not
  empirically derived - they'd need validation against real usage data before being final.

## Architecture

```
com.githubscoring
├── GithubScoringServiceApplication.java   entry point
├── api            RepositoryController, ApiExceptionHandler, request/response DTOs
├── config          ClockConfig, GitHubClientConfig - bean wiring
├── service         RepositorySearchService - orchestrates scoring, sorting, response assembly
├── github          GitHubClient, raw GitHub DTOs
└── scoring         PopularityScorer - pure function, Clock-injected for testability
```

Request flow: `RepositoryController` binds and validates query params → `RepositorySearchService`
calls `GitHubClient`, scores each result via `PopularityScorer`, sorts by score (ties broken by
stars, then repository full name) → response mapped and returned. Validation is manual
(`IllegalArgumentException` + a single `@RestControllerAdvice`) rather than Bean Validation, to
avoid pulling in `spring-boot-starter-validation` for a handful of simple checks.

## Trade-offs

- **One GitHub API call per request, no pagination on our side** - `limit` (max 100) bounds both
  latency and GitHub rate-limit usage. GitHub's own 1000-result cap means very broad queries are
  never fully visible; not worked around, since doing so needs a different GitHub API.
- **No caching or retries** - omitted to keep the challenge focused. Correct cache keys,
  expiration semantics, and freshness expectations are product decisions outside this exercise's
  scope; retries would need a backoff policy that isn't warranted at this scale.
- **No persistence, no auth on our own API** - matches the stated constraints; the service is
  stateless.
- **Blocking `RestClient`, not WebFlux** - one outbound call per request doesn't justify a
  reactive stack.
- **Scoring weights are hardcoded constants**, not a pluggable strategy - the formula is simple
  enough that a strategy abstraction would be premature.

## Known limitations

- **Transport-level failures still surface as Spring Boot's default error body, not `ApiError`.**
  `GitHubClient` maps HTTP error *status codes* via `onStatus(...)` and now applies a connect/read
  timeout, but a connection failure or DNS failure raises `RestClientException` before any HTTP
  response exists, bypassing those handlers. There's no catch-all `@ExceptionHandler(Exception.class)`
  in `ApiExceptionHandler` yet to translate that into the documented shape.
- **No logging, caching, or health/metrics endpoint.** Acceptable for this exercise's scope, but the
  first things a real deployment would need: structured logging around GitHub failures, a short-TTL
  cache keyed by the normalized query (GitHub's Search API rate limit - 10-30 requests/min - is the
  actual throughput ceiling of this service today), and a health/readiness endpoint.

## Deployment

Packaged as a single executable Spring Boot jar (`./mvnw package`, then `java -jar target/*.jar`) -
runs on any host with JDK 25. No Dockerfile or orchestration manifests are included, since none
were requested.

- **Horizontal scaling doesn't scale real throughput.** The service itself is stateless and scales
  out trivially, but GitHub's Search API rate limit (10-30 requests/min) is enforced per
  token/IP, not per instance - running N instances behind a load balancer still shares one ceiling
  unless each instance is configured with a distinct `GITHUB_TOKEN`.
- **Configuration is environment-variable only** (`GITHUB_TOKEN`, `github.api.base-url`) - no
  Spring profiles, no secrets-manager integration. Fine for a single deployment target; a real
  multienvironment rollout would want `application-{profile}.yml` plus a proper secret store
  instead of a raw env var.
- **No graceful shutdown or readiness probe configured.** Combined with the missing health
  endpoint (see Known limitations), a rolling deployment behind an orchestrator like Kubernetes has
  no readiness signal to gate traffic on and won't drain in-flight requests before terminating.

## Testing

```
./mvnw test
```

- `PopularityScorerTest` - pure unit tests, fixed `Clock` for deterministic freshness.
- `GitHubClientTest` / `GitHubClientConfigTest` - unit tests against a mocked HTTP layer
  (`MockRestServiceServer`); no real network calls.
- `RepositorySearchServiceTest` - unit tests with `GitHubClient`/`PopularityScorer` mocked via
  Mockito, covering sorting, tie-breaking, and response metadata.
- `RepositoryControllerIntegrationTest` - `@SpringBootTest` + `MockMvc` exercising the real
  controller → service → scorer → JSON pipeline, with only the outbound `GitHubClient` call
  mocked.
