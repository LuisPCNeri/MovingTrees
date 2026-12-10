package pt.ua.MovingTree.services;

import org.springframework.stereotype.Component;
import pt.ua.MovingTree.entities.Trip;

@Component
public class NoOpTripPaymentProcessor implements TripPaymentProcessor {
    @Override
    public void process(Trip trip) {
    }
}
