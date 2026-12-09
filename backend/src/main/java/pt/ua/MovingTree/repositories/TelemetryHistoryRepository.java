package pt.ua.MovingTree.repositories;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import pt.ua.MovingTree.dtos.TelemetryHistoryItem;
import pt.ua.MovingTree.enums.TelemetryEventType;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.ObjectMapper;

@Repository
public class TelemetryHistoryRepository {
    private final JdbcTemplate jdbc;
    private final ObjectMapper objectMapper;

    public TelemetryHistoryRepository(JdbcTemplate jdbc, ObjectMapper objectMapper) {
        this.jdbc = jdbc;
        this.objectMapper = objectMapper;
    }

    public List<TelemetryHistoryItem> findEvents(
            long vehicleId, Instant from, Instant to, TelemetryEventType type, int page, int size) {
        List<Object> arguments = new ArrayList<>(List.of(vehicleId, Timestamp.from(from), Timestamp.from(to)));
        String filter = filter(type, arguments);
        arguments.add(size);
        arguments.add((long) page * size);
        return jdbc.query("""
                select id, event_type, payload::text as payload, event_time, received_at
                from telemetry_event
                where vehicle_id = ? and event_time >= ? and event_time < ?%s
                order by event_time desc, id desc
                limit ? offset ?
                """.formatted(filter), this::mapEvent, arguments.toArray());
    }

    public long countEvents(long vehicleId, Instant from, Instant to, TelemetryEventType type) {
        List<Object> arguments = new ArrayList<>(List.of(vehicleId, Timestamp.from(from), Timestamp.from(to)));
        String filter = filter(type, arguments);
        return jdbc.queryForObject("""
                select count(*) from telemetry_event
                where vehicle_id = ? and event_time >= ? and event_time < ?%s
                """.formatted(filter), Long.class, arguments.toArray());
    }

    public List<TelemetryHistoryItem> findAggregated(
            long vehicleId,
            Instant from,
            Instant to,
            TelemetryEventType type,
            String bucket,
            int page,
            int size) {
        List<Object> arguments = new ArrayList<>(List.of(bucket, vehicleId, Timestamp.from(from), Timestamp.from(to)));
        String filter = filter(type, arguments);
        arguments.add(size);
        arguments.add((long) page * size);
        return jdbc.query("""
                select time_bucket(cast(? as interval), event_time) as bucket_start,
                       event_type,
                       count(*) as event_count,
                       avg((payload->>'battery_level')::double precision) as avg_battery,
                       min((payload->>'battery_level')::double precision) as min_battery,
                       max((payload->>'battery_level')::double precision) as max_battery,
                       max(event_time) as last_event_time,
                       (array_agg(payload order by event_time desc))[1]::text as last_payload
                from telemetry_event
                where vehicle_id = ? and event_time >= ? and event_time < ?%s
                group by bucket_start, event_type
                order by bucket_start desc, event_type asc
                limit ? offset ?
                """.formatted(filter), this::mapBucket, arguments.toArray());
    }

    public long countAggregated(
            long vehicleId, Instant from, Instant to, TelemetryEventType type, String bucket) {
        List<Object> arguments = new ArrayList<>(List.of(vehicleId, Timestamp.from(from), Timestamp.from(to)));
        String filter = filter(type, arguments);
        arguments.add(bucket);
        return jdbc.queryForObject("""
                select count(*) from (
                    select 1 from telemetry_event
                    where vehicle_id = ? and event_time >= ? and event_time < ?%s
                    group by time_bucket(cast(? as interval), event_time), event_type
                ) aggregated
                """.formatted(filter), Long.class, arguments.toArray());
    }

    private String filter(TelemetryEventType type, List<Object> arguments) {
        if (type == null) {
            return "";
        }
        arguments.add(type.name());
        return " and event_type = ?";
    }

    private TelemetryHistoryItem mapEvent(ResultSet resultSet, int rowNumber) throws SQLException {
        return new TelemetryHistoryItem(
                resultSet.getLong("id"),
                TelemetryEventType.valueOf(resultSet.getString("event_type")),
                resultSet.getTimestamp("event_time").toInstant(),
                resultSet.getTimestamp("received_at").toInstant(),
                payload(resultSet.getString("payload")),
                null,
                null,
                null,
                null,
                null);
    }

    private TelemetryHistoryItem mapBucket(ResultSet resultSet, int rowNumber) throws SQLException {
        return new TelemetryHistoryItem(
                null,
                TelemetryEventType.valueOf(resultSet.getString("event_type")),
                resultSet.getTimestamp("last_event_time").toInstant(),
                null,
                payload(resultSet.getString("last_payload")),
                resultSet.getTimestamp("bucket_start").toInstant(),
                resultSet.getLong("event_count"),
                nullableDouble(resultSet, "avg_battery"),
                nullableDouble(resultSet, "min_battery"),
                nullableDouble(resultSet, "max_battery"));
    }

    private Double nullableDouble(ResultSet resultSet, String column) throws SQLException {
        double value = resultSet.getDouble(column);
        return resultSet.wasNull() ? null : value;
    }

    @SuppressWarnings("unchecked")
    private Map<String, Object> payload(String json) {
        try {
            return objectMapper.readValue(json, Map.class);
        } catch (JacksonException exception) {
            throw new IllegalStateException("Stored telemetry payload is not valid JSON", exception);
        }
    }
}
