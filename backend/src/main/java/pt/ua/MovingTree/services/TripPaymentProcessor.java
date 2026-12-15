package pt.ua.MovingTree.services;

import pt.ua.MovingTree.entities.Trip;
import pt.ua.MovingTree.entities.Reservation;

public interface TripPaymentProcessor {
    void holdDeposit(Reservation reservation);

    void releaseDeposit(Reservation reservation);

    void process(Trip trip);
}
