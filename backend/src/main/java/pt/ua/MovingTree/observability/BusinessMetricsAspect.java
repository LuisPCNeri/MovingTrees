package pt.ua.MovingTree.observability;

import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import java.util.Optional;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.aspectj.lang.reflect.MethodSignature;
import org.springframework.stereotype.Component;
import pt.ua.MovingTree.dtos.AdvanceMaintenanceTicketStatusRequest;
import pt.ua.MovingTree.enums.OccupancyLimitType;

@Aspect
@Component
public class BusinessMetricsAspect {
    private static final String METRIC_NAME = "movingtrees.domain.events";

    private final MeterRegistry meterRegistry;

    public BusinessMetricsAspect(MeterRegistry meterRegistry) {
        this.meterRegistry = meterRegistry;
    }

    @Around("execution(* pt.ua.MovingTree.services.ReservationCreationService.create(..))"
            + " || execution(* pt.ua.MovingTree.services.ReservationCreationService.startImmediate(..))"
            + " || execution(* pt.ua.MovingTree.services.ReservationCancellationService.cancel(..))"
            + " || execution(* pt.ua.MovingTree.services.TripLifecycleService.start(..))"
            + " || execution(* pt.ua.MovingTree.services.TripLifecycleService.end(..))"
            + " || execution(* pt.ua.MovingTree.services.MaintenanceTicketCreationService.create(..))"
            + " || execution(* pt.ua.MovingTree.services.MaintenanceTicketStatusService.advance(..))"
            + " || execution(* pt.ua.MovingTree.services.AutomaticMaintenanceTicketService.createFromFault(..))"
            + " || execution(* pt.ua.MovingTree.services.LedgerTestPaymentAdapter.holdDeposit(..))"
            + " || execution(* pt.ua.MovingTree.services.LedgerTestPaymentAdapter.releaseDeposit(..))"
            + " || execution(* pt.ua.MovingTree.services.LedgerTestPaymentAdapter.process(..))"
            + " || execution(* pt.ua.MovingTree.services.HubOccupancyMonitor.recalculate(..))")
    public Object recordDomainEvent(ProceedingJoinPoint joinPoint) throws Throwable {
        Object result = joinPoint.proceed();
        String className = joinPoint.getSignature().getDeclaringType().getSimpleName();
        String method = ((MethodSignature) joinPoint.getSignature()).getMethod().getName();
        record(joinPoint, className, method, result);
        return result;
    }

    private void record(ProceedingJoinPoint joinPoint, String className, String method, Object result) {
        switch (className + "." + method) {
            case "ReservationCreationService.create" ->
                    increment("reservation", "created", "type", "scheduled");
            case "ReservationCreationService.startImmediate" ->
                    increment("reservation", "created", "type", "immediate");
            case "ReservationCancellationService.cancel" ->
                    increment("reservation", "cancelled");
            case "TripLifecycleService.start" -> increment("trip", "started");
            case "TripLifecycleService.end" -> increment("trip", "ended");
            case "MaintenanceTicketCreationService.create" ->
                    increment("maintenance_ticket", "created", "source", "manual");
            case "MaintenanceTicketStatusService.advance" -> {
                String status = targetStatus(joinPoint);
                increment("maintenance_ticket", "status_changed", "target_status", status);
            }
            case "AutomaticMaintenanceTicketService.createFromFault" -> {
                if (!(result instanceof Optional<?> optional) || optional.isPresent()) {
                    increment("maintenance_ticket", "fault_processed", "source", "telemetry");
                }
            }
            case "LedgerTestPaymentAdapter.holdDeposit" -> increment("payment", "deposit_held");
            case "LedgerTestPaymentAdapter.releaseDeposit" -> increment("payment", "deposit_released");
            case "LedgerTestPaymentAdapter.process" -> increment("payment", "trip_processed");
            case "HubOccupancyMonitor.recalculate" -> {
                increment("occupancy", "recalculated");
                if (result instanceof Optional<?> optional && optional.isPresent()) {
                    String limit = ((Optional<?>) optional)
                            .filter(OccupancyLimitType.class::isInstance)
                            .map(OccupancyLimitType.class::cast)
                            .map(Enum::name)
                            .orElse("UNKNOWN");
                    increment("occupancy", "breach", "limit_type", limit);
                }
            }
            default -> {
            }
        }
    }

    private String targetStatus(ProceedingJoinPoint joinPoint) {
        for (Object argument : joinPoint.getArgs()) {
            if (argument instanceof AdvanceMaintenanceTicketStatusRequest request && request.status() != null) {
                return request.status().name();
            }
        }
        return "UNKNOWN";
    }

    private void increment(String domain, String action, String... tags) {
        Counter.builder(METRIC_NAME)
                .description("Successful domain operations executed by the backend")
                .tags("domain", domain, "action", action)
                .tags(tags)
                .register(meterRegistry)
                .increment();
    }
}
