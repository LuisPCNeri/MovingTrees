package pt.ua.MovingTree.services;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import pt.ua.MovingTree.dtos.PaymentConfigurationResponse;
import pt.ua.MovingTree.dtos.UpdatePaymentConfigurationRequest;

@Service
@Transactional
public class MunicipalPaymentConfigurationUpdateService {
    private final MunicipalRulesService municipalRulesService;

    public MunicipalPaymentConfigurationUpdateService(MunicipalRulesService municipalRulesService) {
        this.municipalRulesService = municipalRulesService;
    }

    public PaymentConfigurationResponse updateMine(UpdatePaymentConfigurationRequest request) {
        var rules = municipalRulesService.updatePaymentConfigurationMine(
                request.depositAmount(), request.overtimeRatePerMinute());
        return new PaymentConfigurationResponse(rules.depositAmount(), rules.overtimeRatePerMinute());
    }
}
