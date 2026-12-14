package pt.ua.MovingTree.controllers;

import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import pt.ua.MovingTree.dtos.PaymentConfigurationResponse;
import pt.ua.MovingTree.exceptions.ForbiddenOperationException;
import pt.ua.MovingTree.services.MunicipalPaymentConfigurationUpdateService;

@WebMvcTest(MunicipalPaymentConfigurationUpdateController.class)
@Import(ApiExceptionHandler.class)
@DisplayName("Municipal payment configuration update controller tests")
class MunicipalPaymentConfigurationUpdateControllerTest {
    @Autowired
    private MockMvc mockMvc;
    @MockitoBean
    private MunicipalPaymentConfigurationUpdateService updateService;

    @Test
    @DisplayName("PUT payment configuration returns the updated values")
    void updatesPaymentConfiguration() throws Exception {
        when(updateService.updateMine(org.mockito.ArgumentMatchers.any()))
                .thenReturn(new PaymentConfigurationResponse(new BigDecimal("15.00"), new BigDecimal("0.25")));

        mockMvc.perform(put("/municipalities/me/payment-config")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"depositAmount\":15,\"overtimeRatePerMinute\":0.25}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.depositAmount").value(15))
                .andExpect(jsonPath("$.overtimeRatePerMinute").value(0.25));
    }

    @Test
    @DisplayName("PUT payment configuration returns bad request for negative values")
    void rejectsNegativeAmounts() throws Exception {
        mockMvc.perform(put("/municipalities/me/payment-config")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"depositAmount\":-1,\"overtimeRatePerMinute\":0}"))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(updateService);
    }

    @Test
    @DisplayName("PUT payment configuration returns forbidden to other roles")
    void forbidsUpdateForOtherRoles() throws Exception {
        when(updateService.updateMine(org.mockito.ArgumentMatchers.any()))
                .thenThrow(new ForbiddenOperationException("Only municipal administrators"));

        mockMvc.perform(put("/municipalities/me/payment-config")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"depositAmount\":15,\"overtimeRatePerMinute\":0.25}"))
                .andExpect(status().isForbidden());
    }
}
