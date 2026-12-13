package pt.ua.MovingTree.config;

import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import jakarta.servlet.http.HttpServletResponse;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.mock.web.MockHttpSession;
import pt.ua.MovingTree.security.HttpSessionCallerContext;
import pt.ua.MovingTree.services.ApiRequestMetricsRecorder;

@ExtendWith(MockitoExtension.class)
@DisplayName("Municipal API metrics filter tests")
class MunicipalApiMetricsFilterTest {
    @Mock
    private ObjectProvider<ApiRequestMetricsRecorder> recorderProvider;
    @Mock
    private ApiRequestMetricsRecorder recorder;

    @Test
    @DisplayName("Tags the request with the municipality ID stored in the session")
    void tagsRequestFromSessionMunicipality() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setMethod("GET");
        request.setRequestURI("/dashboard/technical");
        MockHttpSession session = new MockHttpSession();
        session.setAttribute(HttpSessionCallerContext.MUNICIPALITY_ID_ATTRIBUTE, 42L);
        request.setSession(session);
        MockHttpServletResponse response = new MockHttpServletResponse();
        when(recorderProvider.getIfAvailable()).thenReturn(recorder);

        new MunicipalApiMetricsFilter(recorderProvider).doFilter(
                request, response,
                (servletRequest, servletResponse) ->
                        ((HttpServletResponse) servletResponse).setStatus(503));

        verify(recorderProvider).getIfAvailable();
        verify(recorder).record(
                org.mockito.ArgumentMatchers.eq(42L),
                org.mockito.ArgumentMatchers.eq("GET"),
                org.mockito.ArgumentMatchers.eq("/dashboard/technical"),
                org.mockito.ArgumentMatchers.eq(503),
                org.mockito.ArgumentMatchers.anyLong());
    }

    @Test
    @DisplayName("Skips request metrics when the session has no municipality")
    void skipsRequestWithoutMunicipality() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setMethod("GET");
        request.setRequestURI("/dashboard/technical");
        MockHttpServletResponse response = new MockHttpServletResponse();
        when(recorderProvider.getIfAvailable()).thenReturn(recorder);

        new MunicipalApiMetricsFilter(recorderProvider).doFilter(
                request, response, (servletRequest, servletResponse) -> { });

        org.mockito.Mockito.verifyNoInteractions(recorder);
    }
}
