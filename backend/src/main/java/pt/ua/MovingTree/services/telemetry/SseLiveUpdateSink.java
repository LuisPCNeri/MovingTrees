package pt.ua.MovingTree.services.telemetry;

import java.io.IOException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.MediaType;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;
import pt.ua.MovingTree.dtos.LiveVehicleResponse;

public class SseLiveUpdateSink implements LiveUpdateSink {
    private static final Logger LOGGER = LoggerFactory.getLogger(SseLiveUpdateSink.class);

    private final SseEmitter emitter;

    public SseLiveUpdateSink(SseEmitter emitter) {
        this.emitter = emitter;
    }

    @Override
    public boolean send(long id, LiveVehicleResponse vehicle) {
        try {
            emitter.send(SseEmitter.event()
                    .id(Long.toString(id))
                    .name("vehicle-update")
                    .data(vehicle, MediaType.APPLICATION_JSON));
            return true;
        } catch (IOException | IllegalStateException exception) {
            LOGGER.debug("Live fleet subscriber disconnected", exception);
            return false;
        }
    }

    @Override
    public boolean heartbeat() {
        try {
            emitter.send(SseEmitter.event().comment("keepalive"));
            return true;
        } catch (IOException | IllegalStateException exception) {
            return false;
        }
    }

    @Override
    public void complete() {
        try {
            emitter.complete();
        } catch (IllegalStateException exception) {
            LOGGER.debug("Live fleet emitter already completed", exception);
        }
    }
}
