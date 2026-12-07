package pt.ua.MovingTree.domain;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.time.Instant;
import java.util.stream.Stream;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import app.getxray.xray.junit.customjunitxml.annotations.Requirement;

@DisplayName("Reservation period overlap")
class ReservationPeriodTest {
    private static final Instant BASE = Instant.parse("2030-01-01T10:00:00Z");
    private static final ReservationPeriod EXISTING =
            new ReservationPeriod(BASE, BASE.plusSeconds(3_600));

    @ParameterizedTest(name = "{0}")
    @MethodSource("overlapCases")
    @DisplayName("Compares reservation periods using half-open intervals")
    @Requirement("MT-37")
    void comparesPeriods(String name, ReservationPeriod requested, boolean overlaps) {
        assertEquals(overlaps, EXISTING.overlaps(requested));
    }

    static Stream<Arguments> overlapCases() {
        return Stream.of(
                Arguments.of("adjacent", new ReservationPeriod(BASE.plusSeconds(3_600), BASE.plusSeconds(7_200)),
                        false),
                Arguments.of("contained", new ReservationPeriod(BASE.plusSeconds(900), BASE.plusSeconds(1_800)),
                        true),
                Arguments.of("partial", new ReservationPeriod(BASE.plusSeconds(1_800), BASE.plusSeconds(5_400)),
                        true),
                Arguments.of("identical", new ReservationPeriod(BASE, BASE.plusSeconds(3_600)), true));
    }
}
