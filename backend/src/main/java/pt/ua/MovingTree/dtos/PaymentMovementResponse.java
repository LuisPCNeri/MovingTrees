package pt.ua.MovingTree.dtos;

import java.math.BigDecimal;
import java.time.Instant;
import pt.ua.MovingTree.entities.LedgerEntry;
import pt.ua.MovingTree.enums.LedgerEntryType;

public record PaymentMovementResponse(
        Long id,
        Long teamId,
        String teamName,
        Long workerId,
        String workerName,
        Long vehicleId,
        String vehicleSerial,
        Instant date,
        LedgerEntryType type,
        BigDecimal amount,
        boolean testTransaction) {

    public static PaymentMovementResponse from(LedgerEntry entry) {
        return new PaymentMovementResponse(
                entry.getId(),
                entry.getTeam().getId(),
                entry.getTeam().getName(),
                entry.getWorker().getId(),
                entry.getWorker().getName(),
                entry.getVehicle().getId(),
                entry.getVehicle().getUniqueSerial(),
                entry.getCreatedAt(),
                entry.getType(),
                entry.getAmount(),
                entry.isTestTransaction());
    }
}
