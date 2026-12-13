package pt.ua.MovingTree.controllers;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import app.getxray.xray.junit.customjunitxml.annotations.Requirement;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.web.servlet.MockMvc;
import pt.ua.MovingTree.enums.AppUserRole;
import pt.ua.MovingTree.security.HttpSessionCallerContext;
import pt.ua.MovingTree.support.DashboardTestFixtures;
import pt.ua.MovingTree.support.PostgresIntegrationTest;

@SpringBootTest
@AutoConfigureMockMvc
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
@DisplayName("Dashboard KPI integration tests")
class DashboardKpisIT extends PostgresIntegrationTest {
    private static final Instant FROM = Instant.parse("2026-04-01T00:00:00Z");
    private static final Instant TO = Instant.parse("2026-04-01T01:00:00Z");

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private JdbcTemplate jdbc;

    @Test
    @DisplayName("Reports availability as not met when 85% is below the 90% target")
    @Requirement("MT-51")
    void reportsAvailabilityBelowConfiguredTarget() throws Exception {
        var fixture = DashboardTestFixtures.municipality(jdbc, "dashboard-kpi-target");
        long hubId = DashboardTestFixtures.hub(jdbc, fixture, "main");
        seedAvailability(fixture, hubId, 20, 17, FROM);

        mockMvc.perform(get("/dashboard/kpis")
                        .session(DashboardTestFixtures.administratorSession(fixture))
                        .param("from", FROM.toString())
                        .param("to", TO.toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.availabilityPercent").value(85))
                .andExpect(jsonPath("$.availabilityTargetPercent").value(90))
                .andExpect(jsonPath("$.availabilityTargetMet").value(false));
    }

    @Test
    @DisplayName("Returns safe empty KPIs when the municipality has no fleet data")
    @Requirement("MT-51")
    void returnsEmptyKpisWithoutDivisionByZero() throws Exception {
        var fixture = DashboardTestFixtures.municipality(jdbc, "dashboard-kpi-empty");

        mockMvc.perform(get("/dashboard/kpis")
                        .session(DashboardTestFixtures.administratorSession(fixture))
                        .param("from", FROM.toString())
                        .param("to", TO.toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.utilizationPercent").value(0))
                .andExpect(jsonPath("$.availabilityPercent").value(org.hamcrest.Matchers.nullValue()))
                .andExpect(jsonPath("$.availabilityTargetMet").value(org.hamcrest.Matchers.nullValue()))
                .andExpect(jsonPath("$.tripsPerDay").isEmpty());
    }

    @Test
    @DisplayName("Excludes trips and vehicles belonging to another municipality")
    @Requirement("MT-51")
    void excludesAnotherMunicipalityFromKpis() throws Exception {
        var caller = DashboardTestFixtures.municipality(jdbc, "dashboard-kpi-caller");
        var other = DashboardTestFixtures.municipality(jdbc, "dashboard-kpi-other");
        long callerHub = DashboardTestFixtures.hub(jdbc, caller, "hub");
        long otherHub = DashboardTestFixtures.hub(jdbc, other, "hub");
        var callerVehicle = DashboardTestFixtures.vehicle(jdbc, caller, callerHub, "caller");
        var otherVehicle = DashboardTestFixtures.vehicle(jdbc, other, otherHub, "other");
        DashboardTestFixtures.vehicleStatus(jdbc, callerVehicle.id(), null, "AVAILABLE", FROM);
        DashboardTestFixtures.vehicleStatus(jdbc, otherVehicle.id(), null, "AVAILABLE", FROM);
        DashboardTestFixtures.trip(jdbc, caller, callerVehicle, callerHub, FROM, FROM.plusSeconds(1800));
        DashboardTestFixtures.trip(jdbc, other, otherVehicle, otherHub, FROM, FROM.plusSeconds(3600));

        mockMvc.perform(get("/dashboard/kpis")
                        .session(DashboardTestFixtures.administratorSession(caller))
                        .param("from", FROM.toString())
                        .param("to", TO.toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.availabilityPercent").value(100))
                .andExpect(jsonPath("$.tripsPerDay.length()").value(1))
                .andExpect(jsonPath("$.tripsPerDay[0].tripCount").value(1))
                .andExpect(jsonPath("$.utilizationPercent").value(50));
    }

    @Test
    @DisplayName("Filters KPI trip counts by date range and hub")
    void filtersKpisByPeriodAndHub() throws Exception {
        var fixture = DashboardTestFixtures.municipality(jdbc, "dashboard-kpi-filter");
        long firstHub = DashboardTestFixtures.hub(jdbc, fixture, "first");
        long secondHub = DashboardTestFixtures.hub(jdbc, fixture, "second");
        var firstVehicle = DashboardTestFixtures.vehicle(jdbc, fixture, firstHub, "first");
        var secondVehicle = DashboardTestFixtures.vehicle(jdbc, fixture, secondHub, "second");
        seedAvailability(fixture, firstHub, 1, 1, FROM);
        seedAvailability(fixture, secondHub, 1, 1, FROM);
        DashboardTestFixtures.trip(jdbc, fixture, firstVehicle, firstHub, FROM, FROM.plusSeconds(900));
        DashboardTestFixtures.trip(jdbc, fixture, firstVehicle, firstHub,
                FROM.plus(Duration.ofDays(1)), FROM.plus(Duration.ofDays(1)).plusSeconds(900));
        DashboardTestFixtures.trip(jdbc, fixture, secondVehicle, secondHub, FROM, FROM.plusSeconds(900));

        mockMvc.perform(get("/dashboard/kpis")
                        .session(DashboardTestFixtures.administratorSession(fixture))
                        .param("from", FROM.toString())
                        .param("to", TO.toString())
                        .param("hubId", Long.toString(firstHub)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.tripsPerDay.length()").value(1))
                .andExpect(jsonPath("$.tripsPerDay[0].tripCount").value(1));
    }

    @Test
    @DisplayName("Rejects an invalid date range and forbids non-administrator access")
    void rejectsInvalidRangeAndUnauthorizedCaller() throws Exception {
        var fixture = DashboardTestFixtures.municipality(jdbc, "dashboard-kpi-security");
        mockMvc.perform(get("/dashboard/kpis")
                        .session(DashboardTestFixtures.administratorSession(fixture))
                        .param("from", TO.toString())
                        .param("to", FROM.toString()))
                .andExpect(status().isBadRequest());

        var workerSession = DashboardTestFixtures.administratorSession(fixture);
        workerSession.setAttribute(HttpSessionCallerContext.ROLE_ATTRIBUTE, AppUserRole.FIELD_WORKER);
        mockMvc.perform(get("/dashboard/kpis").session(workerSession))
                .andExpect(status().isForbidden());
    }

    private void seedAvailability(
            DashboardTestFixtures.MunicipalityFixture fixture,
            long hubId,
            int totalVehicles,
            int readyVehicles,
            Instant at) {
        List<DashboardTestFixtures.VehicleFixture> vehicles = new ArrayList<>();
        for (int index = 0; index < totalVehicles; index++) {
            vehicles.add(DashboardTestFixtures.vehicle(jdbc, fixture, hubId, "availability-" + index));
        }
        for (int index = 0; index < vehicles.size(); index++) {
            var vehicle = vehicles.get(index);
            DashboardTestFixtures.vehicleStatus(jdbc, vehicle.id(), null, "AVAILABLE", at);
            if (index >= readyVehicles) {
                DashboardTestFixtures.availability(jdbc, vehicle.id(), "AVAILABLE", "UNAVAILABLE", at);
            }
        }
    }
}
