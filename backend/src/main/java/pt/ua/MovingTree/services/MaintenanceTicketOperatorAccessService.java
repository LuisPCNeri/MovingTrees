package pt.ua.MovingTree.services;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import pt.ua.MovingTree.entities.AppUser;
import pt.ua.MovingTree.enums.AppUserRole;
import pt.ua.MovingTree.enums.AppUserStatus;
import pt.ua.MovingTree.exceptions.ForbiddenOperationException;
import pt.ua.MovingTree.repositories.AppUserRepository;
import pt.ua.MovingTree.security.CallerContext;
import pt.ua.MovingTree.security.CallerGuard;

@Service
@Transactional(readOnly = true)
public class MaintenanceTicketOperatorAccessService {
    private final AppUserRepository userRepository;
    private final CallerGuard callerGuard;
    private final CallerContext callerContext;

    public MaintenanceTicketOperatorAccessService(
            AppUserRepository userRepository, CallerGuard callerGuard, CallerContext callerContext) {
        this.userRepository = userRepository;
        this.callerGuard = callerGuard;
        this.callerContext = callerContext;
    }

    public Operator requireOperator() {
        Long municipalityId = callerGuard.requireFleetOperator();
        Long userId = callerContext.userId();
        if (userId == null) {
            throw new ForbiddenOperationException("Fleet operator session has no user identity");
        }
        AppUser operator = userRepository.findByMunicipality_IdAndId(municipalityId, userId)
                .orElseThrow(() -> new ForbiddenOperationException("Fleet operator is not in this municipality"));
        if (operator.getRole() != AppUserRole.FLEET_OPERATOR || operator.getStatus() != AppUserStatus.ACTIVE) {
            throw new ForbiddenOperationException("Only active fleet operators can manage maintenance tickets");
        }
        return new Operator(municipalityId, operator);
    }

    public record Operator(Long municipalityId, AppUser user) {
    }
}
