package pt.ua.MovingTree.services;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import pt.ua.MovingTree.repositories.AppUserRepository;
import pt.ua.MovingTree.security.CallerGuard;
import static pt.ua.MovingTree.enums.AppUserRole.FIELD_TECHNICIAN;
import static pt.ua.MovingTree.enums.AppUserStatus.ACTIVE;

@DisplayName("Technician listing")
class TechnicianQueryServiceTest {
    private final AppUserRepository userRepository = mock(AppUserRepository.class);
    private final CallerGuard callerGuard = mock(CallerGuard.class);
    private final TechnicianQueryService service = new TechnicianQueryService(userRepository, callerGuard);

    @Test
    @DisplayName("Lists active field technicians for the caller's municipality")
    void filtersUsersByTechnicianRoleAndActiveStatus() {
        when(callerGuard.requireFleetOperator()).thenReturn(17L);
        when(userRepository.findAllByMunicipality_IdAndRoleAndStatusOrderByNameAscIdAsc(
                        17L, FIELD_TECHNICIAN, ACTIVE))
                .thenReturn(List.of());

        assertEquals(List.of(), service.list());
        verify(userRepository).findAllByMunicipality_IdAndRoleAndStatusOrderByNameAscIdAsc(
                17L, FIELD_TECHNICIAN, ACTIVE);
    }
}
