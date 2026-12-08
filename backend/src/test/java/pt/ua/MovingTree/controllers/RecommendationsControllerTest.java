package pt.ua.MovingTree.controllers;

import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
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
import app.getxray.xray.junit.customjunitxml.annotations.Requirement;
import pt.ua.MovingTree.dtos.CreateRecommendationRequest;
import pt.ua.MovingTree.dtos.RecommendationResponse;
import pt.ua.MovingTree.exceptions.ForbiddenOperationException;
import pt.ua.MovingTree.exceptions.HubNotFoundException;
import pt.ua.MovingTree.services.RecommendationService;

@WebMvcTest(controllers = RecommendationsController.class)
@Import(ApiExceptionHandler.class)
@DisplayName("Recommendations controller MockMvc tests")
class RecommendationsControllerTest {
    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private RecommendationService recommendationService;

    @Test
    @DisplayName("POST /recommendations returns 200 with ranked suggestions including load and autonomy")
    @Requirement("MT-36")
    void returns200WithRankedSuggestions() throws Exception {
        RecommendationResponse response = new RecommendationResponse(
                30L,
                50,
                12,
                List.of(
                        new RecommendationResponse.Suggestion(10L, "MT-CB-01", "Cargo Bike", 60.0, 60, 48),
                        new RecommendationResponse.Suggestion(11L, "TR-80", "Tricycle", 90.0, 80, 35)),
                List.of(),
                null);
        when(recommendationService.recommend(new CreateRecommendationRequest(30L, 50, 12)))
                .thenReturn(response);

        mockMvc.perform(post("/recommendations")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"hubId":30,"loadKg":50,"distanceKm":12}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.hubId").value(30))
                .andExpect(jsonPath("$.requiredLoadKg").value(50))
                .andExpect(jsonPath("$.requiredDistanceKm").value(12))
                .andExpect(jsonPath("$.vehicles.length()").value(2))
                .andExpect(jsonPath("$.vehicles[0].id").value(10))
                .andExpect(jsonPath("$.vehicles[0].uniqueSerial").value("MT-CB-01"))
                .andExpect(jsonPath("$.vehicles[0].type").value("Cargo Bike"))
                .andExpect(jsonPath("$.vehicles[0].batteryPercent").value(60.0))
                .andExpect(jsonPath("$.vehicles[0].maxLoadKg").value(60))
                .andExpect(jsonPath("$.vehicles[0].autonomyKm").value(48))
                .andExpect(jsonPath("$.vehicles[1].uniqueSerial").value("TR-80"))
                .andExpect(jsonPath("$.unmet.length()").value(0));
    }

    @Test
    @DisplayName("POST /recommendations returns 200 with an explicit no suitable vehicle payload")
    @Requirement("MT-36")
    void returns200WithExplicitNoSuitableVehiclePayload() throws Exception {
        RecommendationResponse response = new RecommendationResponse(
                30L,
                120,
                12,
                List.of(),
                List.of("loadKg"),
                "No available vehicle can carry 120 kg.");
        when(recommendationService.recommend(new CreateRecommendationRequest(30L, 120, 12)))
                .thenReturn(response);

        mockMvc.perform(post("/recommendations")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"hubId":30,"loadKg":120,"distanceKm":12}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.vehicles.length()").value(0))
                .andExpect(jsonPath("$.unmet[0]").value("loadKg"))
                .andExpect(jsonPath("$.message").value("No available vehicle can carry 120 kg."));
    }

    @Test
    @DisplayName("POST /recommendations returns 200 with both unmet requirements")
    @Requirement("MT-36")
    void returns200WithBothUnmetRequirements() throws Exception {
        RecommendationResponse response = new RecommendationResponse(
                30L,
                120,
                60,
                List.of(),
                List.of("loadKg", "distanceKm"),
                "No available vehicle can carry 120 kg or cover 60 km.");
        when(recommendationService.recommend(new CreateRecommendationRequest(30L, 120, 60)))
                .thenReturn(response);

        mockMvc.perform(post("/recommendations")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"hubId":30,"loadKg":120,"distanceKm":60}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.unmet[0]").value("loadKg"))
                .andExpect(jsonPath("$.unmet[1]").value("distanceKm"))
                .andExpect(jsonPath("$.message")
                        .value("No available vehicle can carry 120 kg or cover 60 km."));
    }

    @Test
    @DisplayName("POST /recommendations returns 400 for zero or negative load, distance, and hub")
    @Requirement("MT-36")
    void returns400ForZeroOrNegativeInput() throws Exception {
        assertBadRequest("""
                {"hubId":30,"loadKg":0,"distanceKm":12}
                """, "loadKg");
        assertBadRequest("""
                {"hubId":30,"loadKg":-1,"distanceKm":12}
                """, "loadKg");
        assertBadRequest("""
                {"hubId":30,"loadKg":50,"distanceKm":0}
                """, "distanceKm");
        assertBadRequest("""
                {"hubId":30,"loadKg":50,"distanceKm":-1}
                """, "distanceKm");
        assertBadRequest("""
                {"hubId":0,"loadKg":50,"distanceKm":12}
                """, "hubId");
        assertBadRequest("""
                {"hubId":-1,"loadKg":50,"distanceKm":12}
                """, "hubId");

        verifyNoInteractions(recommendationService);
    }

    @Test
    @DisplayName("POST /recommendations returns 400 for missing required fields")
    @Requirement("MT-36")
    void returns400ForMissingFields() throws Exception {
        assertBadRequest("""
                {"hubId":30}
                """, "loadKg");
        assertBadRequest("""
                {"hubId":30}
                """, "distanceKm");
        assertBadRequest("""
                {"loadKg":50,"distanceKm":12}
                """, "hubId");

        verifyNoInteractions(recommendationService);
    }

    @Test
    @DisplayName("POST /recommendations returns 400 for a malformed body")
    @Requirement("MT-36")
    void returns400ForMalformedBody() throws Exception {
        mockMvc.perform(post("/recommendations")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Invalid request body"));

        verifyNoInteractions(recommendationService);
    }

    @Test
    @DisplayName("POST /recommendations returns 403 when the caller is not an active field worker")
    @Requirement("MT-36")
    void returns403WhenForbidden() throws Exception {
        when(recommendationService.recommend(new CreateRecommendationRequest(30L, 50, 12)))
                .thenThrow(new ForbiddenOperationException(
                        "Only active field workers can request recommendations"));

        mockMvc.perform(post("/recommendations")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"hubId":30,"loadKg":50,"distanceKm":12}
                                """))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.message")
                        .value("Only active field workers can request recommendations"));
    }

    @Test
    @DisplayName("POST /recommendations returns 404 for a hub outside the caller's municipality")
    @Requirement("MT-36")
    void returns404ForMissingHub() throws Exception {
        when(recommendationService.recommend(new CreateRecommendationRequest(99L, 50, 12)))
                .thenThrow(new HubNotFoundException(99L));

        mockMvc.perform(post("/recommendations")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"hubId":99,"loadKg":50,"distanceKm":12}
                                """))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("Hub not found: 99"));
    }

    private void assertBadRequest(String body, String field) throws Exception {
        mockMvc.perform(post("/recommendations")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors." + field).exists());
    }
}
