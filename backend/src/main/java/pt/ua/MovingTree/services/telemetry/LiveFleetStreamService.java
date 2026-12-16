package pt.ua.MovingTree.services.telemetry;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicLong;
import jakarta.annotation.PreDestroy;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;
import pt.ua.MovingTree.domain.VehicleTelemetryUpdatedEvent;
import pt.ua.MovingTree.dtos.LiveVehicleResponse;

@Service
public class LiveFleetStreamService {
    static final int MAX_BUFFERED_UPDATES = 200;

    private final Map<Long, List<LiveUpdateSink>> subscribers = new ConcurrentHashMap<>();
    private final Map<Long, Deque<BufferedUpdate>> buffer = new ConcurrentHashMap<>();
    private final AtomicLong sequence = new AtomicLong();
    private final Object subscriptionLock = new Object();

    public void subscribe(Long municipalityId, Long lastEventId, LiveUpdateSink sink) {
        List<BufferedUpdate> missed = new ArrayList<>();
        synchronized (subscriptionLock) {
            if (lastEventId == null) {
                subscribers.computeIfAbsent(municipalityId, ignored -> new CopyOnWriteArrayList<>()).add(sink);
                return;
            }
            for (BufferedUpdate update : buffer.getOrDefault(municipalityId, new ArrayDeque<>())) {
                if (update.id() > lastEventId) {
                    missed.add(update);
                }
            }
            subscribers.computeIfAbsent(municipalityId, ignored -> new CopyOnWriteArrayList<>()).add(sink);
        }
        for (BufferedUpdate update : missed) {
            if (!sink.send(update.id(), update.vehicle())) {
                unsubscribe(municipalityId, sink);
                return;
            }
        }
    }

    public void unsubscribe(Long municipalityId, LiveUpdateSink sink) {
        List<LiveUpdateSink> sinks = subscribers.get(municipalityId);
        if (sinks == null) {
            return;
        }
        sinks.remove(sink);
        if (sinks.isEmpty()) {
            subscribers.remove(municipalityId, sinks);
        }
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    public void onVehicleUpdated(VehicleTelemetryUpdatedEvent event) {
        publish(event.municipalityId(), event.vehicle());
    }

    public long publish(Long municipalityId, LiveVehicleResponse vehicle) {
        long id;
        List<LiveUpdateSink> sinks;
        synchronized (subscriptionLock) {
            id = sequence.incrementAndGet();
            Deque<BufferedUpdate> updates =
                    buffer.computeIfAbsent(municipalityId, ignored -> new ArrayDeque<>());
            updates.addLast(new BufferedUpdate(id, vehicle));
            while (updates.size() > MAX_BUFFERED_UPDATES) {
                updates.removeFirst();
            }
            sinks = subscribers.get(municipalityId) == null
                    ? List.of()
                    : List.copyOf(subscribers.get(municipalityId));
        }
        if (sinks != null) {
            for (LiveUpdateSink sink : sinks) {
                if (!sink.send(id, vehicle)) {
                    unsubscribe(municipalityId, sink);
                }
            }
        }
        return id;
    }

    @Scheduled(fixedDelayString = "${telemetry.stream.heartbeat-ms:15000}")
    public void heartbeat() {
        subscribers.forEach((municipalityId, sinks) -> {
            for (LiveUpdateSink sink : sinks) {
                if (!sink.heartbeat()) {
                    unsubscribe(municipalityId, sink);
                }
            }
        });
    }

    @PreDestroy
    public void shutdown() {
        subscribers.forEach((municipalityId, sinks) -> {
            for (LiveUpdateSink sink : List.copyOf(sinks)) {
                sink.complete();
            }
        });
        subscribers.clear();
    }

    public record BufferedUpdate(long id, LiveVehicleResponse vehicle) {
    }
}
