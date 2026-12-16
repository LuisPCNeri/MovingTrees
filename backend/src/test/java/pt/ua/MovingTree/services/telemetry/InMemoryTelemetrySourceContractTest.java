package pt.ua.MovingTree.services.telemetry;

import tools.jackson.databind.ObjectMapper;

class InMemoryTelemetrySourceContractTest extends TelemetrySourceContract {
    private static final String VALID = "{\"schema_version\": 1, \"event_type\": \"battery\", "
            + "\"timestamp\": \"2026-01-01T00:00:00Z\", \"vehicle_id\": \"MT-1\", "
            + "\"municipality\": \"Lisbon\", \"data\": {\"battery_level\": 42}}";

    private InMemoryTelemetrySource source;

    @Override
    protected TelemetrySource createSource() {
        source = new InMemoryTelemetrySource(new TelemetryMessageParser(new ObjectMapper()));
        return source;
    }

    @Override
    protected void sendValidBatteryEvent() {
        source.send("telemetry/Lisbon/MT-1", VALID);
    }

    @Override
    protected void sendMalformedEvent() {
        source.send("telemetry/Lisbon/MT-1", "{not-json");
    }
}
