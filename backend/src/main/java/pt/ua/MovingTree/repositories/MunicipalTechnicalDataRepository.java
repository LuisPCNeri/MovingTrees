package pt.ua.MovingTree.repositories;

import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import pt.ua.MovingTree.dtos.RecentApiErrorResponse;

@Repository
public class MunicipalTechnicalDataRepository {
    private final JdbcTemplate jdbc;

    public MunicipalTechnicalDataRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public TechnicalSample technicalMetrics(Long municipalityId, Instant from, Instant to) {
        HttpMetricSample http = jdbc.queryForObject("""
                select
                    count(*) as request_count,
                    avg(latency_ms)::numeric as average_latency_ms,
                    percentile_cont(0.95) within group (order by latency_ms)::numeric as p95_latency_ms,
                    coalesce(
                        count(*) filter (where status_code >= 500) * 100.0 / nullif(count(*), 0),
                        0
                    )::numeric as error_rate_percent
                from municipal_api_request_metric
                where municipality_id = ?
                  and occurred_at >= cast(? as timestamptz)
                  and occurred_at < cast(? as timestamptz)
                """, (result, row) -> new HttpMetricSample(
                    result.getLong("request_count"),
                    result.getBigDecimal("average_latency_ms"),
                    result.getBigDecimal("p95_latency_ms"),
                    result.getBigDecimal("error_rate_percent")),
                municipalityId, timestamp(from), timestamp(to));
        BigDecimal averageDelay = jdbc.queryForObject("""
                select avg(extract(epoch from (received_at - event_time)))::numeric
                from telemetry_event
                where municipality_id = ?
                  and received_at >= cast(? as timestamptz)
                  and received_at < cast(? as timestamptz)
                """, BigDecimal.class, municipalityId, timestamp(from), timestamp(to));
        return new TechnicalSample(
                http.requestCount(), http.averageLatencyMs(), http.p95LatencyMs(),
                http.errorRatePercent(), averageDelay);
    }

    public void recordApiRequest(
            Long municipalityId, Instant occurredAt, String method, String path, int statusCode, long latencyMs) {
        jdbc.update("""
                insert into municipal_api_request_metric (
                    municipality_id, occurred_at, http_method, request_path, status_code, latency_ms
                ) values (?, ?, ?, ?, ?, ?)
                """, municipalityId, timestamp(occurredAt), method, path, statusCode, latencyMs);
    }

    public List<RecentApiErrorResponse> recentApiErrors(
            Long municipalityId, Instant from, Instant to, int limit) {
        return jdbc.query("""
                select occurred_at, http_method, request_path, status_code, latency_ms
                from municipal_api_request_metric
                where municipality_id = ? and status_code >= 500
                  and occurred_at >= cast(? as timestamptz)
                  and occurred_at < cast(? as timestamptz)
                order by occurred_at desc, id desc
                limit ?
                """, (result, row) -> new RecentApiErrorResponse(
                    result.getTimestamp("occurred_at").toInstant(),
                    result.getString("http_method"),
                    result.getString("request_path"),
                    result.getInt("status_code"),
                    result.getLong("latency_ms")),
                municipalityId, timestamp(from), timestamp(to), limit);
    }

    private Timestamp timestamp(Instant value) {
        return Timestamp.from(value);
    }

    public record TechnicalSample(
            long requestCount,
            BigDecimal averageLatencyMs,
            BigDecimal p95LatencyMs,
            BigDecimal errorRatePercent,
            BigDecimal averageTelemetryDelaySeconds) {
    }

    private record HttpMetricSample(
            long requestCount,
            BigDecimal averageLatencyMs,
            BigDecimal p95LatencyMs,
            BigDecimal errorRatePercent) {
    }
}
