package pt.ua.MovingTree.observability;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

@DisplayName("API endpoint SLO classification tests")
class ApiEndpointClassifierTest {
    @Test
    @DisplayName("Classifies auth, critical read, critical write and other routes")
    void classifiesSloRoutes() {
        assertEquals("auth", ApiEndpointClassifier.classify("POST", "/auth/login"));
        assertEquals("read", ApiEndpointClassifier.classify("GET", "/hubs"));
        assertEquals("read", ApiEndpointClassifier.classify("GET", "/hubs/{hubId}/vehicles"));
        assertEquals("read", ApiEndpointClassifier.classify("POST", "/recommendations"));
        assertEquals("write", ApiEndpointClassifier.classify("POST", "/reservations/immediate"));
        assertEquals("write", ApiEndpointClassifier.classify("POST", "/reservations/{id}/cancel"));
        assertEquals("write", ApiEndpointClassifier.classify("POST", "/trips"));
        assertEquals("write", ApiEndpointClassifier.classify("POST", "/trips/{id}/end"));
        assertEquals("other", ApiEndpointClassifier.classify("GET", "/users"));
        assertEquals("other", ApiEndpointClassifier.classify("DELETE", "/hubs"));
    }
}
