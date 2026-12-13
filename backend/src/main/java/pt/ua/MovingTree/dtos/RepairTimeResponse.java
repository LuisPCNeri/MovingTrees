package pt.ua.MovingTree.dtos;

import java.math.BigDecimal;
import java.time.Instant;

public record RepairTimeResponse(
        BigDecimal averageRepairTimeHours,
        long closedTicketCount,
        Instant from,
        Instant to) {
}
