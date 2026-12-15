package pt.ua.MovingTree.controllers;

import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import pt.ua.MovingTree.dtos.PaymentConfiguration;
import pt.ua.MovingTree.security.Permission;
import pt.ua.MovingTree.security.RequiresPermission;
import pt.ua.MovingTree.services.MunicipalPaymentConfigurationUpdateService;

@RestController
@RequestMapping("/municipalities/me/payment-config")
public class MunicipalPaymentConfigurationUpdateController {
    private final MunicipalPaymentConfigurationUpdateService updateService;

    public MunicipalPaymentConfigurationUpdateController(MunicipalPaymentConfigurationUpdateService updateService) {
        this.updateService = updateService;
    }

    @PutMapping
    @RequiresPermission(Permission.PAYMENT_CONFIG_MANAGE)
    public PaymentConfiguration updateMine(@Valid @RequestBody PaymentConfiguration request) {
        return updateService.updateMine(request);
    }
}
