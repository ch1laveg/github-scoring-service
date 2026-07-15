package com.githubscoring.github;

public class GitHubClientException extends RuntimeException {

    public enum Reason {
        BAD_QUERY,
        RATE_LIMITED,
        UPSTREAM_ERROR
    }

    private final Reason reason;

    public GitHubClientException(Reason reason, String message) {
        super(message);
        this.reason = reason;
    }

    public Reason reason() {
        return reason;
    }
}
