package pt.ua.MovingTree.services;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import pt.ua.MovingTree.dtos.PaymentConfiguration;

@Service
@Transactional
public class MunicipalPaymentConfigurationUpdateService {
    private final MunicipalRulesService municipalRulesService;

    public MunicipalPaymentConfigurationUpdateService(MunicipalRulesService municipalRulesService) {
        this.municipalRulesService = municipalRulesService;
    }

    public PaymentConfiguration updateMine(PaymentConfiguration request) {
        var rules = municipalRulesService.updatePaymentConfigurationMine(
                request.depositAmount(), request.overtimeRatePerMinute());
        return new PaymentConfiguration(rules.depositAmount(), rules.overtimeRatePerMinute());
    }
}
