package pt.ua.MovingTree.controllers;

import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import pt.ua.MovingTree.dtos.PaymentConfigurationResponse;
import pt.ua.MovingTree.exceptions.ForbiddenOperationException;
import pt.ua.MovingTree.services.MunicipalPaymentConfigurationQueryService;

@WebMvcTest(MunicipalPaymentConfigurationController.class)
@Import(ApiExceptionHandler.class)
@DisplayName("Municipal payment configuration controller tests")
class MunicipalPaymentConfigurationControllerTest {
    @Autowired
    private MockMvc mockMvc;
    @MockitoBean
    private MunicipalPaymentConfigurationQueryService queryService;

    @Test
    @DisplayName("GET payment configuration returns the municipal values")
    void returnsConfiguration() throws Exception {
        when(queryService.getMine()).thenReturn(new PaymentConfigurationResponse(
                new BigDecimal("12.50"), new BigDecimal("0.75")));

        mockMvc.perform(get("/municipalities/me/payment-config"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.depositAmount").value(12.5))
                .andExpect(jsonPath("$.overtimeRatePerMinute").value(0.75));
    }

    @Test
    @DisplayName("GET payment configuration returns forbidden to other roles")
    void forbidsConfigurationReadForOtherRoles() throws Exception {
        when(queryService.getMine()).thenThrow(new ForbiddenOperationException("Only municipal administrators"));

        mockMvc.perform(get("/municipalities/me/payment-config"))
                .andExpect(status().isForbidden());
    }

}
