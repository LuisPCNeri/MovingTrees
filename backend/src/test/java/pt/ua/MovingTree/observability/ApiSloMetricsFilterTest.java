package pt.ua.MovingTree.observability;

import static org.junit.jupiter.api.Assertions.assertEquals;

import io.micrometer.core.instrument.Timer;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import jakarta.servlet.FilterChain;
import java.util.concurrent.atomic.AtomicBoolean;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.web.servlet.HandlerMapping;

@DisplayName("API SLO metrics filter tests")
class ApiSloMetricsFilterTest {
    @Test
    @DisplayName("Records a timer tagged with route, status and endpoint class")
    void recordsSloTimer() throws Exception {
        SimpleMeterRegistry registry = new SimpleMeterRegistry();
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/hubs");
        request.setAttribute(HandlerMapping.BEST_MATCHING_PATTERN_ATTRIBUTE, "/hubs");
        MockHttpServletResponse response = new MockHttpServletResponse();
        response.setStatus(200);

        new ApiSloMetricsFilter(registry).doFilter(request, response, (req, res) -> { });

        Timer timer = registry.get(ApiSloMetricsFilter.TIMER_NAME)
                .tag("endpoint_class", "read")
                .tag("method", "GET")
                .tag("route", "/hubs")
                .tag("status", "200")
                .tag("outcome", "success")
                .timer();
        assertEquals(1, timer.count());
    }

    @Test
    @DisplayName("Records a 500 response when the filter chain throws")
    void recordsServerErrorOnException() throws Exception {
        SimpleMeterRegistry registry = new SimpleMeterRegistry();
        MockHttpServletRequest request = new MockHttpServletRequest("POST", "/trips");
        request.setAttribute(HandlerMapping.BEST_MATCHING_PATTERN_ATTRIBUTE, "/trips");
        MockHttpServletResponse response = new MockHttpServletResponse();
        AtomicBoolean thrown = new AtomicBoolean();
        FilterChain chain = (req, res) -> {
            thrown.set(true);
            throw new IllegalStateException("boom");
        };

        try {
            new ApiSloMetricsFilter(registry).doFilter(request, response, chain);
        } catch (IllegalStateException expected) {
            thrown.set(true);
        }

        Timer timer = registry.get(ApiSloMetricsFilter.TIMER_NAME)
                .tag("endpoint_class", "write")
                .tag("status", "500")
                .tag("outcome", "server_error")
                .timer();
        assertEquals(1, timer.count());
        assertEquals(true, thrown.get());
    }

    @Test
    @DisplayName("Skips actuator requests")
    void skipsActuatorRequests() throws Exception {
        SimpleMeterRegistry registry = new SimpleMeterRegistry();
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/actuator/prometheus");
        MockHttpServletResponse response = new MockHttpServletResponse();

        new ApiSloMetricsFilter(registry).doFilter(request, response, (req, res) -> { });

        assertEquals(0, registry.getMeters().size());
    }
}
