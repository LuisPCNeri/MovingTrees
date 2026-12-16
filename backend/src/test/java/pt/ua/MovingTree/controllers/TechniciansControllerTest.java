package pt.ua.MovingTree.controllers;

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
import pt.ua.MovingTree.dtos.TechnicianResponse;
import pt.ua.MovingTree.exceptions.ForbiddenOperationException;
import pt.ua.MovingTree.services.TechnicianQueryService;

@WebMvcTest(controllers = TechniciansController.class)
@Import(ApiExceptionHandler.class)
@DisplayName("Technicians controller MockMvc tests")
class TechniciansControllerTest {
    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private TechnicianQueryService queryService;

    @Test
    @DisplayName("GET /technicians returns technicians for assignment")
    void listsTechnicians() throws Exception {
        when(queryService.list()).thenReturn(List.of(
                new TechnicianResponse(31L, "Pedro Technician", "pedro@example.test", 7L)));

        mockMvc.perform(get("/technicians"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].id").value(31))
                .andExpect(jsonPath("$[0].name").value("Pedro Technician"))
                .andExpect(jsonPath("$[0].teamId").value(7));
    }

    @Test
    @DisplayName("GET /technicians returns 403 when caller is not a fleet operator")
    void rejectsUnauthorizedCaller() throws Exception {
        when(queryService.list()).thenThrow(new ForbiddenOperationException(
                "Only fleet operators can access this operation"));

        mockMvc.perform(get("/technicians"))
                .andExpect(status().isForbidden());
    }
}
