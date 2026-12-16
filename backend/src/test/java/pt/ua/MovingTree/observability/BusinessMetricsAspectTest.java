package pt.ua.MovingTree.observability;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import java.lang.reflect.Method;
import java.util.Optional;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.reflect.MethodSignature;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import pt.ua.MovingTree.dtos.AdvanceMaintenanceTicketStatusRequest;
import pt.ua.MovingTree.enums.MaintenanceTicketStatus;
import pt.ua.MovingTree.enums.OccupancyLimitType;
import pt.ua.MovingTree.services.HubOccupancyMonitor;
import pt.ua.MovingTree.services.MaintenanceTicketStatusService;
import pt.ua.MovingTree.services.ReservationCreationService;
import pt.ua.MovingTree.services.TripLifecycleService;

@DisplayName("Business metrics aspect tests")
class BusinessMetricsAspectTest {
    @Test
    @DisplayName("Counts reservation, trip, ticket, payment and occupancy events")
    void countsDomainEvents() throws Throwable {
        SimpleMeterRegistry registry = new SimpleMeterRegistry();
        BusinessMetricsAspect aspect = new BusinessMetricsAspect(registry);

        invoke(aspect, ReservationCreationService.class, "create", null);
        invoke(aspect, ReservationCreationService.class, "startImmediate", null);
        invoke(aspect, TripLifecycleService.class, "start", null);
        invoke(aspect, HubOccupancyMonitor.class, "recalculate",
                Optional.of(OccupancyLimitType.MINIMUM));
        invoke(aspect, MaintenanceTicketStatusService.class, "advance", null,
                new AdvanceMaintenanceTicketStatusRequest(MaintenanceTicketStatus.CLOSED));

        assertEquals(1, count(registry, "reservation", "created", "type", "scheduled"));
        assertEquals(1, count(registry, "reservation", "created", "type", "immediate"));
        assertEquals(1, count(registry, "trip", "started"));
        assertEquals(1, count(registry, "occupancy", "recalculated"));
        assertEquals(1, count(registry, "occupancy", "breach", "limit_type", "MINIMUM"));
        assertEquals(1, count(registry, "maintenance_ticket", "status_changed", "target_status", "CLOSED"));
    }

    @Test
    @DisplayName("Ignores empty automatic fault mappings")
    void ignoresEmptyAutomaticFaultMapping() throws Throwable {
        SimpleMeterRegistry registry = new SimpleMeterRegistry();
        BusinessMetricsAspect aspect = new BusinessMetricsAspect(registry);

        invoke(aspect, pt.ua.MovingTree.services.AutomaticMaintenanceTicketService.class,
                "createFromFault", Optional.empty());
        invoke(aspect, pt.ua.MovingTree.services.AutomaticMaintenanceTicketService.class,
                "createFromFault", Optional.of("ticket"));

        assertEquals(1, registry.get("movingtrees.domain.events")
                .tag("domain", "maintenance_ticket")
                .tag("action", "fault_processed")
                .tag("source", "telemetry")
                .counter().count());
    }

    private Object invoke(BusinessMetricsAspect aspect, Class<?> type, String method, Object result, Object... args)
            throws Throwable {
        ProceedingJoinPoint joinPoint = mock(ProceedingJoinPoint.class);
        MethodSignature signature = mock(MethodSignature.class);
        Method target = null;
        for (Method candidate : type.getMethods()) {
            if (candidate.getName().equals(method)) {
                target = candidate;
                break;
            }
        }
        when(joinPoint.getSignature()).thenReturn(signature);
        when(signature.getDeclaringType()).thenReturn(type);
        when(signature.getMethod()).thenReturn(target);
        when(joinPoint.proceed()).thenReturn(result);
        when(joinPoint.getArgs()).thenReturn(args);
        return aspect.recordDomainEvent(joinPoint);
    }

    private int count(SimpleMeterRegistry registry, String domain, String action, String... extraTags) {
        var search = registry.get("movingtrees.domain.events")
                .tag("domain", domain)
                .tag("action", action);
        for (int i = 0; i < extraTags.length; i += 2) {
            search = search.tag(extraTags[i], extraTags[i + 1]);
        }
        Counter counter = search.counter();
        return (int) counter.count();
    }
}
