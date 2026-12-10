package pt.ua.MovingTree.services;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import pt.ua.MovingTree.dtos.PaymentConfigurationResponse;
import pt.ua.MovingTree.dtos.UpdatePaymentConfigurationRequest;
import pt.ua.MovingTree.exceptions.MunicipalityNotFoundException;
import pt.ua.MovingTree.repositories.MunicipalityRepository;
import pt.ua.MovingTree.security.CallerGuard;

@Service
@Transactional
public class MunicipalPaymentConfigurationUpdateService {
    private final MunicipalityRepository municipalityRepository;
    private final CallerGuard callerGuard;

    public MunicipalPaymentConfigurationUpdateService(
            MunicipalityRepository municipalityRepository, CallerGuard callerGuard) {
        this.municipalityRepository = municipalityRepository;
        this.callerGuard = callerGuard;
    }

    public PaymentConfigurationResponse updateMine(UpdatePaymentConfigurationRequest request) {
        var municipalityId = callerGuard.requireMunicipalAdministrator();
        var municipality = municipalityRepository.findById(municipalityId)
                .orElseThrow(() -> new MunicipalityNotFoundException(municipalityId));
        municipality.updatePaymentConfiguration(request.depositAmount(), request.overtimeRatePerMinute());
        return PaymentConfigurationResponse.from(municipalityRepository.save(municipality));
    }
}
