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
import pt.ua.MovingTree.dtos.TeamResponse;
import pt.ua.MovingTree.exceptions.ForbiddenOperationException;
import pt.ua.MovingTree.services.TeamQueryService;

@WebMvcTest(controllers = TeamsController.class)
@Import(ApiExceptionHandler.class)
@DisplayName("Teams controller MockMvc tests")
class TeamsControllerTest {
    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private TeamQueryService teamQueryService;

    @Test
    @DisplayName("GET /teams returns teams for an allowed caller")
    void listReturns200() throws Exception {
        when(teamQueryService.list()).thenReturn(List.of(new TeamResponse(7L, "Maintenance")));

        mockMvc.perform(get("/teams"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].id").value(7))
                .andExpect(jsonPath("$[0].name").value("Maintenance"));
    }

    @Test
    @DisplayName("GET /teams returns 403 when caller is not allowed")
    void listReturns403() throws Exception {
        when(teamQueryService.list()).thenThrow(new ForbiddenOperationException("Forbidden"));

        mockMvc.perform(get("/teams"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.message").value("Forbidden"));
    }
}
