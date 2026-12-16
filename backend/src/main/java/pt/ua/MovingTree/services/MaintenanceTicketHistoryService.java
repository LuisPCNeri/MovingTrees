package pt.ua.MovingTree.services;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import pt.ua.MovingTree.entities.AppUser;
import pt.ua.MovingTree.entities.MaintenanceTicket;
import pt.ua.MovingTree.entities.MaintenanceTicketEvent;
import pt.ua.MovingTree.enums.MaintenanceTicketEventType;
import pt.ua.MovingTree.enums.MaintenanceTicketStatus;
import pt.ua.MovingTree.repositories.MaintenanceTicketEventRepository;

@Service
@Transactional
public class MaintenanceTicketHistoryService {
    private final MaintenanceTicketEventRepository eventRepository;

    public MaintenanceTicketHistoryService(MaintenanceTicketEventRepository eventRepository) {
        this.eventRepository = eventRepository;
    }

    public MaintenanceTicketEvent record(
            MaintenanceTicket ticket,
            MaintenanceTicketEventType eventType,
            AppUser actor,
            MaintenanceTicketStatus previousStatus,
            MaintenanceTicketStatus newStatus,
            AppUser previousAssignee,
            AppUser newAssignee) {
        return eventRepository.save(new MaintenanceTicketEvent(
                ticket, eventType, actor, previousStatus, newStatus, previousAssignee, newAssignee));
    }
}
