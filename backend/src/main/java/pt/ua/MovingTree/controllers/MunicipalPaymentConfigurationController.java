package pt.ua.MovingTree.controllers;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import pt.ua.MovingTree.dtos.PaymentConfigurationResponse;
import pt.ua.MovingTree.services.MunicipalPaymentConfigurationQueryService;

@RestController
@RequestMapping("/municipalities/me/payment-config")
public class MunicipalPaymentConfigurationController {
    private final MunicipalPaymentConfigurationQueryService queryService;

    public MunicipalPaymentConfigurationController(MunicipalPaymentConfigurationQueryService queryService) {
        this.queryService = queryService;
    }

    @GetMapping
    public PaymentConfigurationResponse getMine() {
        return queryService.getMine();
    }

}
