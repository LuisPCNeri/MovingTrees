package pt.ua.MovingTree;

import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;
import pt.ua.MovingTree.support.PostgresIntegrationTest;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
@DisplayName("OpenAPI documentation integration tests")
class OpenApiDocumentationIT extends PostgresIntegrationTest {
    @Autowired
    private MockMvc mockMvc;

    @Test
    @DisplayName("GET /v3/api-docs returns OpenAPI document with expected paths")
    void exposesOpenApiDocument() throws Exception {
        mockMvc.perform(get("/v3/api-docs"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.openapi").exists())
                .andExpect(jsonPath("$.paths['/users']").exists())
                .andExpect(jsonPath("$.paths['/users/{id}']").exists())
                .andExpect(jsonPath("$.paths['/teams']").exists())
                .andExpect(jsonPath("$.paths['/fleet/summary']").exists())
                .andExpect(jsonPath("$.paths['/vehicles/{id}/status-history']").exists())
                .andExpect(jsonPath("$.paths['/recommendations']").exists())
                .andExpect(jsonPath("$.paths['/alerts']").exists());
    }

    @Test
    @DisplayName("GET /v3/api-docs.yaml returns OpenAPI YAML document")
    void exposesOpenApiYamlDocument() throws Exception {
        mockMvc.perform(get("/v3/api-docs.yaml"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("openapi:")))
                .andExpect(content().string(containsString("/users:")))
                .andExpect(content().string(containsString("/teams:")));
    }

    @Test
    @DisplayName("GET /swagger-ui/index.html returns Swagger UI page")
    void exposesSwaggerUi() throws Exception {
        mockMvc.perform(get("/swagger-ui/index.html"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Swagger UI")));
    }
}
