package pt.ua.MovingTree.services;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import jakarta.persistence.criteria.CriteriaBuilder;
import jakarta.persistence.criteria.CriteriaQuery;
import jakarta.persistence.criteria.Path;
import jakarta.persistence.criteria.Predicate;
import jakarta.persistence.criteria.Root;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.test.util.ReflectionTestUtils;
import app.getxray.xray.junit.customjunitxml.annotations.Requirement;
import pt.ua.MovingTree.dtos.OccupancyAlertResponse;
import pt.ua.MovingTree.dtos.PagedResponse;
import pt.ua.MovingTree.entities.Hub;
import pt.ua.MovingTree.entities.Municipality;
import pt.ua.MovingTree.entities.OccupancyAlert;
import pt.ua.MovingTree.enums.OccupancyLimitType;
import pt.ua.MovingTree.exceptions.InvalidPagingException;
import pt.ua.MovingTree.exceptions.InvalidVehicleAssignmentException;
import pt.ua.MovingTree.repositories.HubRepository;
import pt.ua.MovingTree.repositories.OccupancyAlertRepository;
import pt.ua.MovingTree.security.CallerGuard;

@ExtendWith(MockitoExtension.class)
class OccupancyAlertQueryServiceTest {
    @Mock
    private OccupancyAlertRepository occupancyAlertRepository;
    @Mock
    private HubRepository hubRepository;
    @Mock
    private CallerGuard callerGuard;
    @Mock
    private Root<OccupancyAlert> root;
    @Mock
    private CriteriaQuery<OccupancyAlert> query;
    @Mock
    private CriteriaBuilder criteriaBuilder;
    @Mock
    private Path<Object> hubPath;
    @Mock
    private Path<Object> municipalityPath;
    @Mock
    private Path<Object> municipalityIdPath;
    @Mock
    private Path<Object> hubIdPath;
    @Mock
    private Path<Object> limitTypePath;
    @Mock
    private Path<Object> clearedAtPath;
    @Mock
    private Predicate municipalityPredicate;
    @Mock
    private Predicate hubPredicate;
    @Mock
    private Predicate limitTypePredicate;
    @Mock
    private Predicate activePredicate;
    @Mock
    private Predicate combinedPredicate;

    @Test
    @SuppressWarnings("unchecked")
    @Requirement("MT-34")
    void composesAllFiltersForCallerMunicipalityAndMapsActiveAlerts() {
        OccupancyAlertQueryService service =
                new OccupancyAlertQueryService(occupancyAlertRepository, hubRepository, callerGuard);
        OccupancyAlert alert = alert(OccupancyLimitType.MINIMUM);
        when(callerGuard.requireFleetOperator()).thenReturn(10L);
        when(hubRepository.existsByIdAndMunicipality_Id(5L, 10L)).thenReturn(true);
        ArgumentCaptor<Specification<OccupancyAlert>> specification =
                ArgumentCaptor.forClass(Specification.class);
        ArgumentCaptor<Pageable> pageable = ArgumentCaptor.forClass(Pageable.class);
        when(occupancyAlertRepository.findAll(specification.capture(), pageable.capture()))
                .thenReturn(new PageImpl<>(List.of(alert), PageRequest.of(0, 20), 1));
        stubMunicipalityAndAlertFilters(true);

        PagedResponse<OccupancyAlertResponse> response =
                service.list(5L, OccupancyLimitType.MINIMUM, true, 0, 20);

        Predicate result = specification.getValue().toPredicate(root, query, criteriaBuilder);
        assertSame(combinedPredicate, result);
        verify(criteriaBuilder)
                .and(municipalityPredicate, hubPredicate, limitTypePredicate, activePredicate);
        assertEquals(
                Sort.by("raisedAt").descending().and(Sort.by("id").descending()),
                pageable.getValue().getSort());
        assertEquals(1, response.totalElements());
        assertTrue(response.content().getFirst().active());
        assertEquals(5L, response.content().getFirst().hub().id());
        assertEquals("Central", response.content().getFirst().hub().name());
        assertEquals(OccupancyLimitType.MINIMUM, response.content().getFirst().limitType());
    }

    @Test
    @SuppressWarnings("unchecked")
    @Requirement("MT-34")
    void filtersHistoricalAlertsWithClearedAtAndMapsInactiveAlerts() {
        OccupancyAlertQueryService service =
                new OccupancyAlertQueryService(occupancyAlertRepository, hubRepository, callerGuard);
        OccupancyAlert alert = alert(OccupancyLimitType.MAXIMUM);
        alert.clear(Instant.parse("2026-01-01T11:00:00Z"));
        when(callerGuard.requireFleetOperator()).thenReturn(10L);
        ArgumentCaptor<Specification<OccupancyAlert>> specification =
                ArgumentCaptor.forClass(Specification.class);
        when(occupancyAlertRepository.findAll(
                        specification.capture(), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(alert), PageRequest.of(0, 20), 1));
        when(root.get("hub")).thenReturn(hubPath);
        when(hubPath.get("municipality")).thenReturn(municipalityPath);
        when(municipalityPath.get("id")).thenReturn(municipalityIdPath);
        when(criteriaBuilder.equal(municipalityIdPath, 10L)).thenReturn(municipalityPredicate);
        when(root.get("clearedAt")).thenReturn(clearedAtPath);
        when(criteriaBuilder.isNotNull(clearedAtPath)).thenReturn(activePredicate);

        PagedResponse<OccupancyAlertResponse> response =
                service.list(null, null, false, 0, 20);

        specification.getValue().toPredicate(root, query, criteriaBuilder);
        verify(criteriaBuilder).isNotNull(clearedAtPath);
        assertFalse(response.content().getFirst().active());
        assertEquals(
                Instant.parse("2026-01-01T11:00:00Z"),
                response.content().getFirst().clearedAt());
    }

    @Test
    void rejectsInvalidPagingBeforeCallingRepositories() {
        OccupancyAlertQueryService service =
                new OccupancyAlertQueryService(occupancyAlertRepository, hubRepository, callerGuard);

        assertThrows(InvalidPagingException.class, () -> service.list(null, null, null, -1, 20));
        assertThrows(InvalidPagingException.class, () -> service.list(null, null, null, 0, 0));
        assertThrows(
                InvalidPagingException.class,
                () -> service.list(null, null, null, 0, OccupancyAlertQueryService.MAX_PAGE_SIZE + 1));

        verifyNoInteractions(callerGuard, hubRepository, occupancyAlertRepository);
    }

    @Test
    @Requirement("MT-34")
    void rejectsHubFilterFromAnotherMunicipality() {
        OccupancyAlertQueryService service =
                new OccupancyAlertQueryService(occupancyAlertRepository, hubRepository, callerGuard);
        when(callerGuard.requireFleetOperator()).thenReturn(10L);
        when(hubRepository.existsByIdAndMunicipality_Id(5L, 10L)).thenReturn(false);

        InvalidVehicleAssignmentException exception = assertThrows(
                InvalidVehicleAssignmentException.class,
                () -> service.list(5L, null, null, 0, 20));

        assertEquals("hubId", exception.getField());
        verify(occupancyAlertRepository, never()).findAll(any(Specification.class), any(Pageable.class));
    }

    private void stubMunicipalityAndAlertFilters(boolean active) {
        when(root.get("hub")).thenReturn(hubPath);
        when(hubPath.get("municipality")).thenReturn(municipalityPath);
        when(municipalityPath.get("id")).thenReturn(municipalityIdPath);
        when(criteriaBuilder.equal(municipalityIdPath, 10L)).thenReturn(municipalityPredicate);
        when(hubPath.get("id")).thenReturn(hubIdPath);
        when(criteriaBuilder.equal(hubIdPath, 5L)).thenReturn(hubPredicate);
        when(root.get("limitType")).thenReturn(limitTypePath);
        when(criteriaBuilder.equal(limitTypePath, OccupancyLimitType.MINIMUM))
                .thenReturn(limitTypePredicate);
        when(root.get("clearedAt")).thenReturn(clearedAtPath);
        when(criteriaBuilder.isNull(clearedAtPath)).thenReturn(activePredicate);
        when(criteriaBuilder.and(
                        municipalityPredicate, hubPredicate, limitTypePredicate, activePredicate))
                .thenReturn(combinedPredicate);
    }

    private OccupancyAlert alert(OccupancyLimitType limitType) {
        Municipality municipality = new Municipality("Caller municipality");
        Hub hub = new Hub(municipality, "Central", 0, 0);
        ReflectionTestUtils.setField(hub, "id", 5L);
        OccupancyAlert alert = new OccupancyAlert(
                hub, limitType, Instant.parse("2026-01-01T10:00:00Z"));
        ReflectionTestUtils.setField(alert, "id", 9L);
        return alert;
    }
}
