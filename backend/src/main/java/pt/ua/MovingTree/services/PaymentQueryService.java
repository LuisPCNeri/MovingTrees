package pt.ua.MovingTree.services;

import java.time.Instant;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import pt.ua.MovingTree.dtos.PagedResponse;
import pt.ua.MovingTree.dtos.PaymentMovementResponse;
import pt.ua.MovingTree.exceptions.InvalidPagingException;
import pt.ua.MovingTree.exceptions.InvalidReservationPeriodException;
import pt.ua.MovingTree.exceptions.InvalidTripFilterException;
import pt.ua.MovingTree.exceptions.PaymentMovementNotFoundException;
import pt.ua.MovingTree.repositories.LedgerEntryRepository;
import pt.ua.MovingTree.security.CallerGuard;

@Service
@Transactional(readOnly = true)
public class PaymentQueryService {
    private static final int MAX_PAGE_SIZE = 100;
    private static final Instant PERIOD_START = Instant.EPOCH;
    private static final Instant PERIOD_END = Instant.parse("9999-12-31T23:59:59Z");

    private final LedgerEntryRepository ledgerEntryRepository;
    private final CallerGuard callerGuard;

    public PaymentQueryService(LedgerEntryRepository ledgerEntryRepository, CallerGuard callerGuard) {
        this.ledgerEntryRepository = ledgerEntryRepository;
        this.callerGuard = callerGuard;
    }

    public PagedResponse<PaymentMovementResponse> list(
            Long teamId, Instant from, Instant to, int page, int size) {
        if (page < 0) {
            throw new InvalidPagingException("page must be greater than or equal to 0");
        }
        if (size < 1 || size > MAX_PAGE_SIZE) {
            throw new InvalidPagingException("size must be between 1 and " + MAX_PAGE_SIZE);
        }
        if (from != null && to != null && !from.isBefore(to)) {
            throw new InvalidReservationPeriodException("Payment period from must be before to");
        }
        if (teamId != null && teamId < 1) {
            throw new InvalidTripFilterException("teamId must be a positive integer");
        }

        Long municipalityId = callerGuard.requireMunicipalAdministrator();
        var pageable = PageRequest.of(page, size, Sort.by(
                Sort.Order.desc("createdAt"), Sort.Order.desc("id")));
        return PagedResponse.from(ledgerEntryRepository.findForMunicipality(
                        municipalityId,
                        teamId,
                        from == null ? PERIOD_START : from,
                        to == null ? PERIOD_END : to,
                        pageable)
                .map(PaymentMovementResponse::from));
    }

    public PaymentMovementResponse get(Long movementId) {
        Long municipalityId = callerGuard.requireMunicipalAdministrator();
        return ledgerEntryRepository.findByIdAndMunicipality_Id(movementId, municipalityId)
                .map(PaymentMovementResponse::from)
                .orElseThrow(() -> new PaymentMovementNotFoundException(movementId));
    }
}
