package pt.ua.MovingTree.controllers;

import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import pt.ua.MovingTree.dtos.BookableVehicleResponse;
import pt.ua.MovingTree.enums.VehicleStatus;
import pt.ua.MovingTree.exceptions.ForbiddenOperationException;
import pt.ua.MovingTree.exceptions.HubNotFoundException;
import pt.ua.MovingTree.exceptions.InvalidVehicleAssignmentException;
import pt.ua.MovingTree.services.HubBookableVehiclesService;
import pt.ua.MovingTree.services.HubService;

@WebMvcTest(controllers = HubsController.class)
@Import(ApiExceptionHandler.class)
@DisplayName("Hubs controller MockMvc tests")
class HubsControllerTest {
    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private HubService hubService;
    @MockitoBean
    private HubBookableVehiclesService hubBookableVehiclesService;

    @Test
    @DisplayName("GET /hubs/{hubId}/vehicles returns 200 with specifications, battery, and availability")
    void returns200WithAvailableVehicles() throws Exception {
        BookableVehicleResponse cargoBike = new BookableVehicleResponse(
                10L,
                "CB-60",
                VehicleStatus.AVAILABLE,
                true,
                60.0,
                new BookableVehicleResponse.HubSummary(5L, "Parque Central"),
                new BookableVehicleResponse.TypeSummary(2L, "Cargo Bike", 750, 60, 48));

        when(hubBookableVehiclesService.browseAvailableVehicles(5L, null, null, null)).thenReturn(List.of(cargoBike));

        mockMvc.perform(get("/hubs/{hubId}/vehicles", 5L))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].id").value(10))
                .andExpect(jsonPath("$[0].uniqueSerial").value("CB-60"))
                .andExpect(jsonPath("$[0].status").value("AVAILABLE"))
                .andExpect(jsonPath("$[0].available").value(true))
                .andExpect(jsonPath("$[0].batteryPercent").value(60.0))
                .andExpect(jsonPath("$[0].hub.id").value(5))
                .andExpect(jsonPath("$[0].hub.name").value("Parque Central"))
                .andExpect(jsonPath("$[0].type.id").value(2))
                .andExpect(jsonPath("$[0].type.name").value("Cargo Bike"))
                .andExpect(jsonPath("$[0].type.batteryCapacity").value(750))
                .andExpect(jsonPath("$[0].type.maxLoad").value(60))
                .andExpect(jsonPath("$[0].type.autonomy").value(48));
    }

    @Test
    @DisplayName("GET /hubs/{hubId}/vehicles returns 200 with empty list when none match")
    void returns200WithEmptyList() throws Exception {
        when(hubBookableVehiclesService.browseAvailableVehicles(5L, 2L, null, null)).thenReturn(List.of());

        mockMvc.perform(get("/hubs/{hubId}/vehicles", 5L).param("typeId", "2"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(0));
    }

    @Test
    @DisplayName("GET /hubs/{hubId}/vehicles returns 404 for foreign or missing hub")
    void returns404ForForeignHub() throws Exception {
        when(hubBookableVehiclesService.browseAvailableVehicles(99L, null, null, null))
                .thenThrow(new HubNotFoundException(99L));

        mockMvc.perform(get("/hubs/{hubId}/vehicles", 99L))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("Hub not found: 99"));
    }

    @Test
    @DisplayName("GET /hubs/{hubId}/vehicles returns 403 when caller is forbidden")
    void returns403WhenForbidden() throws Exception {
        when(hubBookableVehiclesService.browseAvailableVehicles(5L, null, null, null))
                .thenThrow(new ForbiddenOperationException("Only field workers can browse available vehicles"));

        mockMvc.perform(get("/hubs/{hubId}/vehicles", 5L))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.message").value("Only field workers can browse available vehicles"));
    }

    @Test
    @DisplayName("GET /hubs/{hubId}/vehicles returns 400 when typeId is invalid or parameters are malformed")
    void returns400OnInvalidOrMalformedParameters() throws Exception {
        when(hubBookableVehiclesService.browseAvailableVehicles(5L, 888L, null, null))
                .thenThrow(new InvalidVehicleAssignmentException(
                        "typeId", "Vehicle type does not exist in the caller's municipality"));

        mockMvc.perform(get("/hubs/{hubId}/vehicles", 5L).param("typeId", "888"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.typeId").exists());

        mockMvc.perform(get("/hubs/{hubId}/vehicles", "abc"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Invalid request parameter"));

        mockMvc.perform(get("/hubs/{hubId}/vehicles", 5L).param("typeId", "not-a-long"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Invalid request parameter"));

        verifyNoInteractions(hubService);
    }

    @Test
    @DisplayName("GET /hubs/{hubId}/vehicles applies minLoad and minAutonomy filters together")
    void returns200WithLoadAndAutonomyFilters() throws Exception {
        BookableVehicleResponse cargoBike = new BookableVehicleResponse(
                10L,
                "CB-60",
                VehicleStatus.AVAILABLE,
                true,
                60.0,
                new BookableVehicleResponse.HubSummary(5L, "Parque Central"),
                new BookableVehicleResponse.TypeSummary(2L, "Cargo Bike", 750, 60, 48));

        when(hubBookableVehiclesService.browseAvailableVehicles(5L, null, 50, 30))
                .thenReturn(List.of(cargoBike));

        mockMvc.perform(get("/hubs/{hubId}/vehicles", 5L)
                        .param("minLoad", "50")
                        .param("minAutonomy", "30"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].uniqueSerial").value("CB-60"))
                .andExpect(jsonPath("$[0].type.maxLoad").value(60))
                .andExpect(jsonPath("$[0].type.autonomy").value(48));
    }

    @Test
    @DisplayName("GET /hubs/{hubId}/vehicles returns 400 for negative or non-numeric minLoad/minAutonomy")
    void returns400ForInvalidLoadOrAutonomyFilters() throws Exception {
        when(hubBookableVehiclesService.browseAvailableVehicles(5L, null, -1, null))
                .thenThrow(new InvalidVehicleAssignmentException("minLoad", "minLoad must be non-negative"));
        when(hubBookableVehiclesService.browseAvailableVehicles(5L, null, null, -1))
                .thenThrow(new InvalidVehicleAssignmentException("minAutonomy", "minAutonomy must be non-negative"));

        mockMvc.perform(get("/hubs/{hubId}/vehicles", 5L).param("minLoad", "-1"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.minLoad").exists());

        mockMvc.perform(get("/hubs/{hubId}/vehicles", 5L).param("minAutonomy", "-1"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.minAutonomy").exists());

        mockMvc.perform(get("/hubs/{hubId}/vehicles", 5L).param("minLoad", "abc"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Invalid request parameter"));

        mockMvc.perform(get("/hubs/{hubId}/vehicles", 5L).param("minAutonomy", "1.5"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Invalid request parameter"));

        verifyNoInteractions(hubService);
    }

    @Test
    @DisplayName("GET /hubs returns 200 for allowed caller (including field worker)")
    void listHubsReturns200() throws Exception {
        when(hubService.list()).thenReturn(List.of(new pt.ua.MovingTree.dtos.HubResponse(1L, "Central", 0.0, 0.0, false, "Aveiro", 2)));

        mockMvc.perform(get("/hubs"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].name").value("Central"));
    }

    @Test
    @DisplayName("GET /hubs returns 403 when caller is not allowed")
    void listHubsReturns403() throws Exception {
        when(hubService.list()).thenThrow(new ForbiddenOperationException("Forbidden"));

        mockMvc.perform(get("/hubs"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.message").value("Forbidden"));
    }

    @Test
    @DisplayName("Hub write methods still return 403 for field worker")
    void hubWriteMethodsStillForbidden() throws Exception {
        when(hubService.register(org.mockito.ArgumentMatchers.any()))
                .thenThrow(new ForbiddenOperationException("Only fleet operators can access this operation"));
        when(hubService.update(org.mockito.ArgumentMatchers.eq(1L), org.mockito.ArgumentMatchers.any()))
                .thenThrow(new ForbiddenOperationException("Only fleet operators can access this operation"));

        String body = "{\"name\":\"Central\",\"latitude\":0.0,\"longitude\":0.0,\"greenSpace\":false}";
        mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post("/hubs")
                        .contentType(org.springframework.http.MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isForbidden());
        mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put("/hubs/{id}", 1L)
                        .contentType(org.springframework.http.MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isForbidden());
    }
}
