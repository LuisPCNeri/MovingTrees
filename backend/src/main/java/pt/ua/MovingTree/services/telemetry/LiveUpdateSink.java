package pt.ua.MovingTree.services.telemetry;

import pt.ua.MovingTree.dtos.LiveVehicleResponse;

public interface LiveUpdateSink {
    boolean send(long id, LiveVehicleResponse vehicle);

    boolean heartbeat();

    void complete();
}
