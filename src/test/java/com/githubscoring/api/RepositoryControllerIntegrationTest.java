package com.githubscoring.api;

import com.githubscoring.github.GitHubClient;
import com.githubscoring.github.GitHubClientException;
import com.githubscoring.github.GitHubRepositoryItem;
import com.githubscoring.github.GitHubSearchResponse;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Instant;
import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class RepositoryControllerIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private GitHubClient gitHubClient;

    @Test
    void validRequestReturnsRankedRepositories() throws Exception {
        GitHubRepositoryItem item = new GitHubRepositoryItem(
                "spring-boot", "spring-projects/spring-boot", "https://github.com/spring-projects/spring-boot",
                "Spring Boot", "Java", 75000, 41000,
                Instant.parse("2012-10-19T15:02:57Z"), Instant.parse("2026-07-14T09:00:00Z"), false
        );
        when(gitHubClient.search(any(), any(), any(), anyInt()))
                .thenReturn(new GitHubSearchResponse(12450, List.of(item)));

        mockMvc.perform(get("/api/repositories/search").param("query", "spring"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.returnedCount").value(1))
                .andExpect(jsonPath("$.githubTotalCount").value(12450))
                .andExpect(jsonPath("$.repositories[0].name").value("spring-boot"))
                .andExpect(jsonPath("$.repositories[0].fullName").value("spring-projects/spring-boot"))
                .andExpect(jsonPath("$.repositories[0].url").value("https://github.com/spring-projects/spring-boot"))
                .andExpect(jsonPath("$.repositories[0].stars").value(75000))
                .andExpect(jsonPath("$.repositories[0].forks").value(41000))
                .andExpect(jsonPath("$.repositories[0].archived").value(false))
                .andExpect(jsonPath("$.repositories[0].score").exists());
    }

    @Test
    void missingQueryReturns400() throws Exception {
        mockMvc.perform(get("/api/repositories/search"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void blankQueryReturns400() throws Exception {
        mockMvc.perform(get("/api/repositories/search").param("query", " "))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.message").value("query must not be blank"));
    }

    @Test
    void blankLanguageReturns400() throws Exception {
        mockMvc.perform(get("/api/repositories/search")
                        .param("query", "spring")
                        .param("language", " "))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("language must not be blank when provided"));
    }

    @Test
    void malformedCreatedAfterReturns400() throws Exception {
        mockMvc.perform(get("/api/repositories/search")
                        .param("query", "spring")
                        .param("createdAfter", "not-a-date"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("createdAfter must be a valid ISO date"));
    }

    @Test
    void limitOutOfRangeReturns400() throws Exception {
        mockMvc.perform(get("/api/repositories/search")
                        .param("query", "spring")
                        .param("limit", "101"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("limit must be between 1 and 100"));
    }

    @Test
    void gitHubBadQueryMapsToBadRequest() throws Exception {
        when(gitHubClient.search(any(), any(), any(), anyInt()))
                .thenThrow(new GitHubClientException(GitHubClientException.Reason.BAD_QUERY, "bad query"));

        mockMvc.perform(get("/api/repositories/search").param("query", "spring"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400));
    }

    @Test
    void gitHubRateLimitMapsToTooManyRequests() throws Exception {
        when(gitHubClient.search(any(), any(), any(), anyInt()))
                .thenThrow(new GitHubClientException(GitHubClientException.Reason.RATE_LIMITED, "rate limited"));

        mockMvc.perform(get("/api/repositories/search").param("query", "spring"))
                .andExpect(status().isTooManyRequests())
                .andExpect(jsonPath("$.status").value(429));
    }

    @Test
    void gitHubUpstreamErrorMapsToBadGateway() throws Exception {
        when(gitHubClient.search(any(), any(), any(), anyInt()))
                .thenThrow(new GitHubClientException(GitHubClientException.Reason.UPSTREAM_ERROR, "upstream error"));

        mockMvc.perform(get("/api/repositories/search").param("query", "spring"))
                .andExpect(status().isBadGateway())
                .andExpect(jsonPath("$.status").value(502));
    }
}
