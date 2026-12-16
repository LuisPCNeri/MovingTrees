package pt.ua.MovingTree.dtos;

import java.math.BigDecimal;
import pt.ua.MovingTree.entities.Reservation;

public record TripChargesResponse(
        Long tripId,
        BigDecimal deposit,
        BigDecimal overtime,
        BigDecimal total) {

    public static TripChargesResponse from(Reservation reservation) {
        return from(reservation.getId(), reservation.getDepositCharge(), reservation.getOvertimeCharge());
    }

    public static TripChargesResponse from(Long tripId, BigDecimal deposit, BigDecimal overtime) {
        return new TripChargesResponse(tripId, deposit, overtime, deposit.add(overtime));
    }
}
