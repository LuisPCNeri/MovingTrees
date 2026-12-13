package pt.ua.MovingTree.controllers;

import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;
import pt.ua.MovingTree.security.CallerGuard;
import pt.ua.MovingTree.security.Permission;
import pt.ua.MovingTree.security.RequiresPermission;
import pt.ua.MovingTree.services.telemetry.LiveFleetStreamService;
import pt.ua.MovingTree.services.telemetry.SseLiveUpdateSink;

@RestController
@RequestMapping("/fleet/live")
public class LiveFleetStreamController {
    private static final long STREAM_TIMEOUT_MS = 30 * 60 * 1000L;

    private final CallerGuard callerGuard;
    private final LiveFleetStreamService streamService;

    public LiveFleetStreamController(CallerGuard callerGuard, LiveFleetStreamService streamService) {
        this.callerGuard = callerGuard;
        this.streamService = streamService;
    }

    @GetMapping(value = "/stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    @RequiresPermission(Permission.FLEET_READ)
    public SseEmitter stream(
            @RequestHeader(name = "Last-Event-ID", required = false) Long lastEventId) {
        Long municipalityId = callerGuard.requireFleetOperator();
        SseEmitter emitter = new SseEmitter(STREAM_TIMEOUT_MS);
        SseLiveUpdateSink sink = new SseLiveUpdateSink(emitter);
        emitter.onCompletion(() -> streamService.unsubscribe(municipalityId, sink));
        emitter.onTimeout(() -> {
            streamService.unsubscribe(municipalityId, sink);
            emitter.complete();
        });
        emitter.onError(exception -> streamService.unsubscribe(municipalityId, sink));
        streamService.subscribe(municipalityId, lastEventId, sink);
        return emitter;
    }
}
