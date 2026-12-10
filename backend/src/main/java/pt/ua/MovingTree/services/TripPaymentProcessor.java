package pt.ua.MovingTree.services;

import pt.ua.MovingTree.entities.Trip;

public interface TripPaymentProcessor {
    void process(Trip trip);
}
