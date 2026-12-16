package pt.ua.MovingTree.controllers;

import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import pt.ua.MovingTree.dtos.VehicleTypeResponse;
import pt.ua.MovingTree.exceptions.ForbiddenOperationException;
import pt.ua.MovingTree.services.VehicleTypeService;

@WebMvcTest(controllers = VehicleTypesController.class)
@Import(ApiExceptionHandler.class)
@DisplayName("Vehicle types controller MockMvc tests")
class VehicleTypesControllerTest {
    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private VehicleTypeService vehicleTypeService;

    @Test
    @DisplayName("GET /vehicle-types returns 200 for allowed caller")
    void listReturns200() throws Exception {
        when(vehicleTypeService.list()).thenReturn(List.of(new VehicleTypeResponse(1L, "E-Bike", 500, 15, 40, 7L)));

        mockMvc.perform(get("/vehicle-types"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].name").value("E-Bike"));
    }

    @Test
    @DisplayName("GET /vehicle-types returns 403 when caller is not allowed")
    void listReturns403() throws Exception {
        when(vehicleTypeService.list()).thenThrow(new ForbiddenOperationException("Forbidden"));

        mockMvc.perform(get("/vehicle-types"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.message").value("Forbidden"));
    }

    @Test
    @DisplayName("Write methods still return 403 for field worker")
    void writeMethodsStillForbidden() throws Exception {
        when(vehicleTypeService.create(org.mockito.ArgumentMatchers.any()))
                .thenThrow(new ForbiddenOperationException("Only fleet operators can access this operation"));
        when(vehicleTypeService.update(org.mockito.ArgumentMatchers.eq(1L), org.mockito.ArgumentMatchers.any()))
                .thenThrow(new ForbiddenOperationException("Only fleet operators can access this operation"));
        org.mockito.Mockito.doThrow(new ForbiddenOperationException("Only fleet operators can access this operation"))
                .when(vehicleTypeService).delete(1L);

        String body = "{\"name\":\"E-Bike\",\"batteryCapacity\":500,\"maxLoad\":15,\"autonomy\":40}";
        mockMvc.perform(post("/vehicle-types").contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isForbidden());
        mockMvc.perform(put("/vehicle-types/{id}", 1L).contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isForbidden());
        mockMvc.perform(delete("/vehicle-types/{id}", 1L))
                .andExpect(status().isForbidden());
    }
}
