package pt.ua.MovingTree.config;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import jakarta.servlet.http.HttpSession;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;
import pt.ua.MovingTree.services.ApiRequestMetricsRecorder;

@Component
@Order(Ordered.LOWEST_PRECEDENCE - 20)
public class MunicipalApiMetricsFilter extends OncePerRequestFilter {
    private final ObjectProvider<ApiRequestMetricsRecorder> metricsRecorderProvider;

    public MunicipalApiMetricsFilter(ObjectProvider<ApiRequestMetricsRecorder> metricsRecorderProvider) {
        this.metricsRecorderProvider = metricsRecorderProvider;
    }

    @Override
    protected void doFilterInternal(
            HttpServletRequest request, HttpServletResponse response, FilterChain filterChain)
            throws ServletException, IOException {
        Long municipalityId = municipalityId(request.getSession(false));
        ApiRequestMetricsRecorder metricsRecorder = metricsRecorderProvider.getIfAvailable();
        if (municipalityId == null || metricsRecorder == null) {
            filterChain.doFilter(request, response);
            return;
        }

        long startedAt = System.nanoTime();
        boolean failed = false;
        try {
            filterChain.doFilter(request, response);
        } catch (IOException | ServletException | RuntimeException exception) {
            failed = true;
            throw exception;
        } finally {
            long latencyMs = (System.nanoTime() - startedAt) / 1_000_000L;
            int status = failed ? HttpServletResponse.SC_INTERNAL_SERVER_ERROR : response.getStatus();
            metricsRecorder.record(
                    municipalityId, request.getMethod(), request.getRequestURI(), status, latencyMs);
        }
    }

    private Long municipalityId(HttpSession session) {
        if (session == null) {
            return null;
        }
        Object value = session.getAttribute(pt.ua.MovingTree.security.HttpSessionCallerContext
                .MUNICIPALITY_ID_ATTRIBUTE);
        return value instanceof Number number ? number.longValue() : null;
    }
}
