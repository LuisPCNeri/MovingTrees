package pt.ua.MovingTree.repositories;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

@DisplayName("BookableVehicleFilter unit tests")
class BookableVehicleFilterTest {

    @Test
    @DisplayName("Accepts valid municipality and boundary filter values")
    void acceptsValidBoundaryFilterValues() {
        BookableVehicleFilter filter = new BookableVehicleFilter(1L, 2L, 3L, 0, 0, 0.0);
        assertEquals(1L, filter.municipalityId());
        assertEquals(2L, filter.hubId());
        assertEquals(3L, filter.typeId());
        assertEquals(0, filter.minLoad());
        assertEquals(0, filter.minAutonomy());
        assertEquals(0.0, filter.minBatteryPercent());

        BookableVehicleFilter maxBattery = new BookableVehicleFilter(1L, null, null, null, null, 100.0);
        assertEquals(100.0, maxBattery.minBatteryPercent());

        assertNotNull(VehicleSpecifications.bookableInMunicipality(filter));
    }

    @Test
    @DisplayName("Rejects null or non-positive municipalityId")
    void rejectsInvalidMunicipalityId() {
        assertThrows(IllegalArgumentException.class, () -> BookableVehicleFilter.forMunicipality(null));
        assertThrows(IllegalArgumentException.class, () -> BookableVehicleFilter.forMunicipality(0L));
        assertThrows(IllegalArgumentException.class, () -> BookableVehicleFilter.forMunicipality(-5L));
        assertThrows(IllegalArgumentException.class, () -> VehicleSpecifications.bookableInMunicipality((Long) null));
        assertThrows(IllegalArgumentException.class,
                () -> VehicleSpecifications.bookableInMunicipality((BookableVehicleFilter) null));
    }

    @ParameterizedTest
    @ValueSource(longs = {0L, -1L})
    @DisplayName("Rejects non-positive hubId and typeId")
    void rejectsNonPositiveHubOrTypeId(long invalidId) {
        assertThrows(IllegalArgumentException.class,
                () -> new BookableVehicleFilter(1L, invalidId, null, null, null, null));
        assertThrows(IllegalArgumentException.class,
                () -> new BookableVehicleFilter(1L, null, invalidId, null, null, null));
    }

    @Test
    @DisplayName("Rejects negative load and autonomy")
    void rejectsNegativeLoadAndAutonomy() {
        assertThrows(IllegalArgumentException.class,
                () -> new BookableVehicleFilter(1L, null, null, -1, null, null));
        assertThrows(IllegalArgumentException.class,
                () -> new BookableVehicleFilter(1L, null, null, null, -1, null));
    }

    @ParameterizedTest
    @ValueSource(doubles = {-0.1, 100.1, Double.NaN, Double.POSITIVE_INFINITY, Double.NEGATIVE_INFINITY})
    @DisplayName("Rejects out-of-range or non-finite battery thresholds")
    void rejectsInvalidBatteryThresholds(double invalidBattery) {
        assertThrows(IllegalArgumentException.class,
                () -> new BookableVehicleFilter(1L, null, null, null, null, invalidBattery));
    }
}
