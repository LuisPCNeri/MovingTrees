package pt.ua.MovingTree.services;

import pt.ua.MovingTree.entities.MaintenanceTicket;

public interface AutomaticTicketCreatedNotifier {
    void notifyOperators(MaintenanceTicket ticket);
}
