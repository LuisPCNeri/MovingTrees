package pt.ua.MovingTree.controllers;

import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import pt.ua.MovingTree.dtos.PagedResponse;
import pt.ua.MovingTree.dtos.PaymentMovementResponse;
import pt.ua.MovingTree.enums.LedgerEntryType;
import pt.ua.MovingTree.exceptions.ForbiddenOperationException;
import pt.ua.MovingTree.exceptions.InvalidPagingException;
import pt.ua.MovingTree.exceptions.InvalidReservationPeriodException;
import pt.ua.MovingTree.exceptions.PaymentMovementNotFoundException;
import pt.ua.MovingTree.services.PaymentQueryService;

@WebMvcTest(controllers = PaymentsController.class)
@Import(ApiExceptionHandler.class)
class PaymentsControllerTest {
    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private PaymentQueryService paymentQueryService;

    @Test
    void listsFilteredPaymentMovements() throws Exception {
        Instant from = Instant.parse("2026-01-01T00:00:00Z");
        Instant to = Instant.parse("2026-02-01T00:00:00Z");
        when(paymentQueryService.list(4L, from, to, 0, 20)).thenReturn(new PagedResponse<>(List.of(
                new PaymentMovementResponse(1L, 4L, "Maintenance", 7L, "Ana", 9L, "MT-9",
                        from, LedgerEntryType.DEPOSIT_HOLD, new BigDecimal("20.00"), true)), 0, 20, 1, 1));

        mockMvc.perform(get("/payments")
                        .param("teamId", "4")
                        .param("from", from.toString())
                        .param("to", to.toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].teamId").value(4))
                .andExpect(jsonPath("$.content[0].teamName").value("Maintenance"))
                .andExpect(jsonPath("$.content[0].workerName").value("Ana"))
                .andExpect(jsonPath("$.content[0].vehicleSerial").value("MT-9"))
                .andExpect(jsonPath("$.content[0].type").value("DEPOSIT_HOLD"))
                .andExpect(jsonPath("$.content[0].amount").value(20.00))
                .andExpect(jsonPath("$.content[0].testTransaction").value(true));
    }

    @Test
    void rejectsInvalidPeriodWith400() throws Exception {
        Instant bound = Instant.parse("2026-01-01T00:00:00Z");
        when(paymentQueryService.list(null, bound, bound, 0, 20))
                .thenThrow(new InvalidReservationPeriodException("Payment period from must be before to"));

        mockMvc.perform(get("/payments").param("from", bound.toString()).param("to", bound.toString()))
                .andExpect(status().isBadRequest());
    }

    @Test
    void rejectsUnauthorizedCallerWith403() throws Exception {
        when(paymentQueryService.list(null, null, null, 0, 20))
                .thenThrow(new ForbiddenOperationException("Only municipal administrators can access this operation"));

        mockMvc.perform(get("/payments"))
                .andExpect(status().isForbidden());
    }

    @Test
    void rejectsMalformedDatesAndInvalidPagingWith400() throws Exception {
        when(paymentQueryService.list(null, null, null, -1, 20))
                .thenThrow(new InvalidPagingException("page must be greater than or equal to 0"));
        when(paymentQueryService.list(null, null, null, 0, 101))
                .thenThrow(new InvalidPagingException("size must be between 1 and 100"));
        mockMvc.perform(get("/payments").param("from", "not-an-instant"))
                .andExpect(status().isBadRequest());
        mockMvc.perform(get("/payments").param("page", "-1"))
                .andExpect(status().isBadRequest());
        mockMvc.perform(get("/payments").param("size", "101"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void getsPaymentMovementByIdAndReturns404WhenNotFound() throws Exception {
        when(paymentQueryService.get(3L)).thenReturn(new PaymentMovementResponse(
                3L, 4L, "Maintenance", 7L, "Ana", 9L, "MT-9",
                Instant.parse("2026-01-01T00:00:00Z"), LedgerEntryType.DEPOSIT_HOLD,
                new BigDecimal("20.00"), true));
        when(paymentQueryService.get(999L)).thenThrow(new PaymentMovementNotFoundException(999L));

        mockMvc.perform(get("/payments/3"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(3))
                .andExpect(jsonPath("$.testTransaction").value(true));
        mockMvc.perform(get("/payments/999"))
                .andExpect(status().isNotFound());
    }
}
