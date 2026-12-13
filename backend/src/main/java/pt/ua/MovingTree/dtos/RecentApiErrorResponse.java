package pt.ua.MovingTree.dtos;

import java.time.Instant;

public record RecentApiErrorResponse(
        Instant occurredAt, String httpMethod, String requestPath, int statusCode, long latencyMs) {
}
