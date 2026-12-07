package pt.ua.MovingTree.dtos;

import java.time.Instant;

public record BookedIntervalResponse(Instant startAt, Instant endAt) {
}
