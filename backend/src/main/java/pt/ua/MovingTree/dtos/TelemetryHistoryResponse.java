package pt.ua.MovingTree.dtos;

public record TelemetryHistoryResponse(
        boolean aggregated,
        String bucketSize,
        PagedResponse<TelemetryHistoryItem> events) {
}
