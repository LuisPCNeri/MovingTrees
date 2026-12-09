package pt.ua.MovingTree.services;

import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import pt.ua.MovingTree.dtos.TechnicianResponse;
import pt.ua.MovingTree.enums.AppUserRole;
import pt.ua.MovingTree.enums.AppUserStatus;
import pt.ua.MovingTree.repositories.AppUserRepository;
import pt.ua.MovingTree.security.CallerGuard;

@Service
@Transactional(readOnly = true)
public class TechnicianQueryService {
    private final AppUserRepository userRepository;
    private final CallerGuard callerGuard;

    public TechnicianQueryService(AppUserRepository userRepository, CallerGuard callerGuard) {
        this.userRepository = userRepository;
        this.callerGuard = callerGuard;
    }

    public List<TechnicianResponse> list() {
        Long municipalityId = callerGuard.requireFleetOperator();
        return userRepository.findAllByMunicipality_IdAndRoleAndStatusOrderByNameAscIdAsc(
                        municipalityId, AppUserRole.FIELD_TECHNICIAN, AppUserStatus.ACTIVE)
                .stream()
                .map(TechnicianResponse::from)
                .toList();
    }
}
