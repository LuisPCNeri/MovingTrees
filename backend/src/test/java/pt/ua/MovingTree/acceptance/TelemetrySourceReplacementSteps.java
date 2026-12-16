package pt.ua.MovingTree.acceptance;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.time.Instant;
import java.util.Map;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import io.cucumber.java.en.Given;
import io.cucumber.java.en.Then;
import io.cucumber.java.en.When;
import pt.ua.MovingTree.domain.TelemetryEvent;
import pt.ua.MovingTree.enums.TelemetryEventType;
import pt.ua.MovingTree.services.telemetry.TelemetryEventProcessor;
import pt.ua.MovingTree.services.telemetry.TelemetrySource;

public class TelemetrySourceReplacementSteps {
    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private TelemetryEventProcessor processor;

    @Autowired
    private PasswordEncoder passwordEncoder;

    private AcceptanceFixture fixture;

    @Given("a registered vehicle is ready for an alternate telemetry source")
    public void registeredVehicleIsReady() {
        fixture = AcceptanceFixture.create(jdbc, passwordEncoder);
    }

    @When("the alternate source emits a battery reading for that vehicle")
    public void alternateSourceEmitsBatteryReading() {
        Instant eventTime = Instant.now().minusSeconds(1);
        TelemetryEvent event = new TelemetryEvent(
                fixture.municipalityName(),
                fixture.vehicleSerial(),
                TelemetryEventType.BATTERY,
                Map.of("battery_level", 37.0),
                eventTime,
                Instant.now());

        TelemetrySource alternateSource = new TelemetrySource() {
            @Override
            public void start(TelemetryEventSink sink) {
            sink.onEvent(event);
            }

            @Override
            public void close() {
                // This test source has no external resources to release.
            }
        };

        alternateSource.start(processor::accept);
        alternateSource.close();
    }

    @Then("the vehicle state and telemetry history reflect the event")
    public void vehicleStateAndHistoryReflectEvent() {
        assertEquals(37.0, jdbc.queryForObject(
                "select battery_percent from vehicle where id = ?",
                Double.class,
                fixture.vehicleId()));
        assertEquals(1, jdbc.queryForObject("""
                select count(*) from telemetry_event
                where vehicle_id = ? and event_type = 'BATTERY'
                  and payload->>'battery_level' = '37.0'
                """, Integer.class, fixture.vehicleId()));
    }
}
