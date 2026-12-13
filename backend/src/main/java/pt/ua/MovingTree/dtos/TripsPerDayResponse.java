package pt.ua.MovingTree.dtos;

import java.time.LocalDate;

public record TripsPerDayResponse(LocalDate day, long tripCount) {
}
