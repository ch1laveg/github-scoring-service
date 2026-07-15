package com.githubscoring.api;

import com.githubscoring.application.RepositorySearchService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.time.format.DateTimeParseException;

@RestController
@RequestMapping("/api/repositories")
public class RepositoryController {

    private static final int DEFAULT_LIMIT = 30;
    private static final int MIN_LIMIT = 1;
    private static final int MAX_LIMIT = 100;

    private final RepositorySearchService searchService;

    public RepositoryController(RepositorySearchService searchService) {
        this.searchService = searchService;
    }

    @GetMapping("/search")
    public RepositorySearchResponse search(
            @RequestParam String query,
            @RequestParam(required = false) String language,
            @RequestParam(required = false) String createdAfter,
            @RequestParam(required = false) String limit) {

        validateQuery(query);
        validateLanguage(language);
        LocalDate parsedCreatedAfter = parseCreatedAfter(createdAfter);
        int parsedLimit = parseLimit(limit);

        return searchService.search(query, language, parsedCreatedAfter, parsedLimit);
    }

    private void validateQuery(String query) {
        if (query == null || query.isBlank()) {
            throw new IllegalArgumentException("query must not be blank");
        }
    }

    private void validateLanguage(String language) {
        if (language != null && language.isBlank()) {
            throw new IllegalArgumentException("language must not be blank when provided");
        }
    }

    private LocalDate parseCreatedAfter(String createdAfter) {
        if (createdAfter == null) {
            return null;
        }
        try {
            return LocalDate.parse(createdAfter);
        } catch (DateTimeParseException e) {
            throw new IllegalArgumentException("createdAfter must be a valid ISO date");
        }
    }

    private int parseLimit(String limit) {
        if (limit == null) {
            return DEFAULT_LIMIT;
        }
        int value;
        try {
            value = Integer.parseInt(limit);
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException("limit must be a valid integer");
        }
        if (value < MIN_LIMIT || value > MAX_LIMIT) {
            throw new IllegalArgumentException("limit must be between " + MIN_LIMIT + " and " + MAX_LIMIT);
        }
        return value;
    }
}
