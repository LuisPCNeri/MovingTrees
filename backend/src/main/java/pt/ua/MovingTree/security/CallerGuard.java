package pt.ua.MovingTree.security;

import org.springframework.stereotype.Component;
import pt.ua.MovingTree.enums.AppUserRole;
import pt.ua.MovingTree.exceptions.ForbiddenOperationException;

@Component
public class CallerGuard {
    private final CallerContext callerContext;

    public CallerGuard(CallerContext callerContext) {
        this.callerContext = callerContext;
    }

    public Long requireMunicipalAdministrator() {
        if (callerContext.role() != AppUserRole.MUNICIPAL_ADMINISTRATOR || callerContext.municipalityId() == null) {
            throw new ForbiddenOperationException("Only municipal administrators can access this operation");
        }
        return callerContext.municipalityId();
    }

    public Long requireFleetOperator() {
        if (callerContext.role() != AppUserRole.FLEET_OPERATOR || callerContext.municipalityId() == null) {
            throw new ForbiddenOperationException("Only fleet operators can access this operation");
        }
        return callerContext.municipalityId();
    }

    public Long requireFieldWorker() {
        if (callerContext.role() != AppUserRole.FIELD_WORKER
                || callerContext.municipalityId() == null
                || callerContext.userId() == null) {
            throw new ForbiddenOperationException("Only field workers can create reservations");
        }
        return callerContext.municipalityId();
    }

    public Long requireFieldWorkerAccess() {
        if (callerContext.role() != AppUserRole.FIELD_WORKER || callerContext.municipalityId() == null) {
            throw new ForbiddenOperationException("Only field workers can access vehicle availability");
        }
        return callerContext.municipalityId();
    }

    public CallerIdentity requireFieldTechnician() {
        Long municipalityId = callerContext.municipalityId();
        Long userId = callerContext.userId();
        if (callerContext.role() != AppUserRole.FIELD_TECHNICIAN || municipalityId == null || userId == null) {
            throw new ForbiddenOperationException("Only field technicians can access their maintenance queue");
        }
        return new CallerIdentity(municipalityId, AppUserRole.FIELD_TECHNICIAN, userId);
    }

    public CallerIdentity requireFieldWorkerTripViewer() {
        Long municipalityId = callerContext.municipalityId();
        Long userId = callerContext.userId();
        if (callerContext.role() != AppUserRole.FIELD_WORKER || municipalityId == null || userId == null) {
            throw new ForbiddenOperationException("Only field workers can view their trips");
        }
        return new CallerIdentity(municipalityId, AppUserRole.FIELD_WORKER, userId);
    }

    public Long requireCallerUserId() {
        Long userId = callerContext.userId();
        if (userId == null) {
            throw new ForbiddenOperationException("Reservation caller has no user identity");
        }
        return userId;
    }

    public CallerIdentity requireReservationViewer() {
        Long municipalityId = callerContext.municipalityId();
        AppUserRole role = callerContext.role();
        if (municipalityId == null || (role != AppUserRole.FIELD_WORKER && role != AppUserRole.FLEET_OPERATOR)) {
            throw new ForbiddenOperationException("Only reservation owners or fleet operators can view reservations");
        }
        Long userId = callerContext.userId();
        if (role == AppUserRole.FIELD_WORKER && userId == null) {
            throw new ForbiddenOperationException("Reservation caller has no user identity");
        }
        return new CallerIdentity(municipalityId, role, userId);
    }

    public CallerIdentity requireFleetOperatorOrFieldWorker() {
        Long municipalityId = callerContext.municipalityId();
        AppUserRole role = callerContext.role();
        if (municipalityId == null || (role != AppUserRole.FLEET_OPERATOR && role != AppUserRole.FIELD_WORKER)) {
            throw new ForbiddenOperationException("Only fleet operators or field workers can access this operation");
        }
        Long userId = callerContext.userId();
        if (role == AppUserRole.FIELD_WORKER && userId == null) {
            throw new ForbiddenOperationException("Field worker caller has no user identity");
        }
        return new CallerIdentity(municipalityId, role, userId);
    }

    /** Vehicle type readers: fleet operators and field workers, plus municipal administrators who set team restrictions. */
    public CallerIdentity requireVehicleTypeReader() {
        if (callerContext.role() == AppUserRole.MUNICIPAL_ADMINISTRATOR && callerContext.municipalityId() != null) {
            return new CallerIdentity(callerContext.municipalityId(), AppUserRole.MUNICIPAL_ADMINISTRATOR, callerContext.userId());
        }
        return requireFleetOperatorOrFieldWorker();
    }

    public record CallerIdentity(Long municipalityId, AppUserRole role, Long userId) {
    }
}
