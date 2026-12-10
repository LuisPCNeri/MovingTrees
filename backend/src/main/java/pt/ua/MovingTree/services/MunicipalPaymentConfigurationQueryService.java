package pt.ua.MovingTree.services;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import pt.ua.MovingTree.dtos.PaymentConfigurationResponse;
import pt.ua.MovingTree.exceptions.MunicipalityNotFoundException;
import pt.ua.MovingTree.repositories.MunicipalityRepository;
import pt.ua.MovingTree.security.CallerGuard;

@Service
@Transactional(readOnly = true)
public class MunicipalPaymentConfigurationQueryService {
    private final MunicipalityRepository municipalityRepository;
    private final CallerGuard callerGuard;

    public MunicipalPaymentConfigurationQueryService(
            MunicipalityRepository municipalityRepository, CallerGuard callerGuard) {
        this.municipalityRepository = municipalityRepository;
        this.callerGuard = callerGuard;
    }

    public PaymentConfigurationResponse getMine() {
        var municipalityId = callerGuard.requireMunicipalAdministrator();
        return PaymentConfigurationResponse.from(municipalityRepository.findById(municipalityId)
                .orElseThrow(() -> new MunicipalityNotFoundException(municipalityId)));
    }
}
