package pt.ua.MovingTree.controllers;

import java.time.Instant;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import pt.ua.MovingTree.dtos.PagedResponse;
import pt.ua.MovingTree.dtos.PaymentMovementResponse;
import pt.ua.MovingTree.security.Permission;
import pt.ua.MovingTree.security.RequiresPermission;
import pt.ua.MovingTree.services.PaymentQueryService;

@RestController
@RequestMapping("/payments")
public class PaymentsController {
    private final PaymentQueryService paymentQueryService;

    public PaymentsController(PaymentQueryService paymentQueryService) {
        this.paymentQueryService = paymentQueryService;
    }

    @GetMapping
    @RequiresPermission(Permission.PAYMENT_VIEW)
    public PagedResponse<PaymentMovementResponse> list(
            @RequestParam(required = false) Long teamId,
            @RequestParam(required = false) Instant from,
            @RequestParam(required = false) Instant to,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return paymentQueryService.list(teamId, from, to, page, size);
    }

    @GetMapping("/{id}")
    @RequiresPermission(Permission.PAYMENT_VIEW)
    public PaymentMovementResponse get(@PathVariable Long id) {
        return paymentQueryService.get(id);
    }
}
