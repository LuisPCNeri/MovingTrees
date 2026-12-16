package pt.ua.MovingTree.repositories;

import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import pt.ua.MovingTree.dtos.HubDistributionResponse;
import pt.ua.MovingTree.dtos.TripsPerDayResponse;

@Repository
public class DashboardDataRepository {
    private final JdbcTemplate jdbc;

    public DashboardDataRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public Optional<Instant> firstDataAt(Long municipalityId, Long hubId) {
        Timestamp first = jdbc.queryForObject("""
                select min(data_at) from (
                    select trip.started_at as data_at
                    from trip
                    where trip.municipality_id = ?
                      and (cast(? as bigint) is null or trip.origin_hub_id = cast(? as bigint))
                    union all
                    select status_event.occurred_at
                    from vehicle_status_event status_event
                    join vehicle on vehicle.id = status_event.vehicle_id
                    where vehicle.municipality_id = ?
                      and (cast(? as bigint) is null or vehicle.hub_id = cast(? as bigint))
                    union all
                    select availability_event.occurred_at
                    from availability_event
                    join vehicle on vehicle.id = availability_event.vehicle_id
                    where vehicle.municipality_id = ?
                      and (cast(? as bigint) is null or vehicle.hub_id = cast(? as bigint))
                    union all
                    select repair.closed_at
                    from dashboard_closed_ticket_repairs repair
                    where repair.municipality_id = ?
                      and (cast(? as bigint) is null or repair.hub_id = cast(? as bigint))
                ) data
                """, Timestamp.class,
                municipalityId, hubId, hubId,
                municipalityId, hubId, hubId,
                municipalityId, hubId, hubId,
                municipalityId, hubId, hubId);
        return Optional.ofNullable(first).map(Timestamp::toInstant);
    }

    public ServiceAggregate aggregate(
            Long municipalityId, Long hubId, Instant from, Instant to) {
        Long activeVehicles = jdbc.queryForObject("""
                select count(*) from vehicle
                where municipality_id = ? and active = true and deleted = false
                  and (cast(? as bigint) is null or hub_id = cast(? as bigint))
                """, Long.class, municipalityId, hubId, hubId);
        BigDecimal tripSeconds = jdbc.queryForObject("""
                select coalesce(sum(greatest(
                    0,
                    extract(epoch from (
                        least(coalesce(ended_at, cast(? as timestamptz)), cast(? as timestamptz))
                        - greatest(started_at, cast(? as timestamptz))
                    ))
                )), 0)
                from dashboard_trip_intervals
                where municipality_id = ?
                  and started_at < cast(? as timestamptz)
                  and (ended_at is null or ended_at > cast(? as timestamptz))
                  and (cast(? as bigint) is null or hub_id = cast(? as bigint))
                """, BigDecimal.class,
                timestamp(to), timestamp(to), timestamp(from),
                municipalityId, timestamp(to), timestamp(from), hubId, hubId);
        ReadinessAggregate readiness = jdbc.queryForObject("""
                select
                    coalesce(sum(case when is_ready then overlap_seconds else 0 end), 0) as ready_seconds,
                    coalesce(sum(overlap_seconds), 0) as observed_seconds
                from (
                    select is_ready, greatest(
                        0,
                        extract(epoch from (
                            least(coalesce(ready_to, cast(? as timestamptz)), cast(? as timestamptz))
                            - greatest(ready_from, cast(? as timestamptz))
                        ))
                    ) as overlap_seconds
                    from dashboard_vehicle_readiness_intervals
                    where municipality_id = ? and active = true and deleted = false
                      and ready_from < cast(? as timestamptz)
                      and (ready_to is null or ready_to > cast(? as timestamptz))
                      and (cast(? as bigint) is null or hub_id = cast(? as bigint))
                ) intervals
                """, (result, row) -> new ReadinessAggregate(
                    result.getBigDecimal("ready_seconds"), result.getBigDecimal("observed_seconds")),
                timestamp(to), timestamp(to), timestamp(from),
                municipalityId, timestamp(to), timestamp(from), hubId, hubId);
        return new ServiceAggregate(activeVehicles == null ? 0 : activeVehicles, tripSeconds,
                readiness.readySeconds(), readiness.observedSeconds());
    }

    public List<TripsPerDayResponse> tripsPerDay(
            Long municipalityId, Long hubId, Instant from, Instant to) {
        return jdbc.query("""
                select (started_at at time zone 'UTC')::date as trip_day, count(*) as trip_count
                from dashboard_trip_intervals
                where municipality_id = ?
                  and started_at >= cast(? as timestamptz)
                  and started_at < cast(? as timestamptz)
                  and (cast(? as bigint) is null or hub_id = cast(? as bigint))
                group by (started_at at time zone 'UTC')::date
                order by trip_day
                """, (result, row) -> new TripsPerDayResponse(
                        result.getObject("trip_day", LocalDate.class), result.getLong("trip_count")),
                municipalityId, timestamp(from), timestamp(to), hubId, hubId);
    }

    public RepairAggregate averageRepairTimeHours(
            Long municipalityId, Long hubId, Instant from, Instant to) {
        return jdbc.queryForObject("""
                select count(*) as ticket_count, avg(repair_seconds) / 3600.0 as average_hours
                from dashboard_closed_ticket_repairs
                where municipality_id = ?
                  and closed_at >= cast(? as timestamptz)
                  and closed_at < cast(? as timestamptz)
                  and (cast(? as bigint) is null or hub_id = cast(? as bigint))
                """, (result, row) -> new RepairAggregate(
                    result.getLong("ticket_count"), result.getBigDecimal("average_hours")),
                municipalityId, timestamp(from), timestamp(to), hubId, hubId);
    }

    public List<HubDistributionResponse> hubDistribution(Long municipalityId, Long hubId) {
        return jdbc.query("""
                select hub.id, hub.name, count(vehicle.id) as vehicle_count
                from hub
                left join vehicle on vehicle.hub_id = hub.id and vehicle.deleted = false
                where hub.municipality_id = ?
                  and (cast(? as bigint) is null or hub.id = cast(? as bigint))
                group by hub.id, hub.name
                order by hub.name, hub.id
                """, (result, row) -> new HubDistributionResponse(
                    result.getLong("id"), result.getString("name"), result.getLong("vehicle_count")),
                municipalityId, hubId, hubId);
    }

    private Timestamp timestamp(Instant value) {
        return Timestamp.from(value);
    }

    public record ServiceAggregate(
            long activeVehicleCount,
            BigDecimal tripSeconds,
            BigDecimal readyVehicleSeconds,
            BigDecimal observedVehicleSeconds) {
    }

    public record RepairAggregate(long closedTicketCount, BigDecimal averageHours) {
    }

    private record ReadinessAggregate(BigDecimal readySeconds, BigDecimal observedSeconds) {
    }
}
