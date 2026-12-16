package pt.ua.MovingTree.controllers;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;
import pt.ua.MovingTree.exceptions.ForbiddenOperationException;
import pt.ua.MovingTree.security.CallerGuard;
import pt.ua.MovingTree.services.telemetry.LiveFleetStreamService;

@ExtendWith(MockitoExtension.class)
class LiveFleetStreamControllerTest {
    @Mock
    private CallerGuard callerGuard;
    @Mock
    private LiveFleetStreamService streamService;

    @InjectMocks
    private LiveFleetStreamController controller;

    @Test
    @DisplayName("Subscribes the caller to the live stream of the caller's municipality")
    void subscribesCallerToMunicipalityStream() {
        when(callerGuard.requireFleetOperator()).thenReturn(7L);

        SseEmitter emitter = controller.stream(null);

        assertNotNull(emitter);
        verify(streamService).subscribe(eq(7L), isNull(), any());
    }

    @Test
    @DisplayName("Resumes the live stream from the last received event")
    void resumesFromLastReceivedEvent() {
        when(callerGuard.requireFleetOperator()).thenReturn(7L);

        controller.stream(42L);

        verify(streamService).subscribe(eq(7L), eq(42L), any());
    }

    @Test
    @DisplayName("Rejects live stream access for non fleet operators")
    void rejectsNonFleetOperator() {
        when(callerGuard.requireFleetOperator()).thenThrow(new ForbiddenOperationException("forbidden"));

        assertThrows(ForbiddenOperationException.class, () -> controller.stream(null));
    }
}
