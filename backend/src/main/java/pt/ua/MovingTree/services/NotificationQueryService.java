package pt.ua.MovingTree.services;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import pt.ua.MovingTree.dtos.NotificationResponse;
import pt.ua.MovingTree.dtos.PagedResponse;
import pt.ua.MovingTree.repositories.NotificationRepository;
import pt.ua.MovingTree.security.CallerGuard;

@Service
@Transactional(readOnly = true)
public class NotificationQueryService {
    public static final int MAX_PAGE_SIZE = Paging.MAX_PAGE_SIZE;

    private final NotificationRepository notificationRepository;
    private final CallerGuard callerGuard;

    public NotificationQueryService(
            NotificationRepository notificationRepository, CallerGuard callerGuard) {
        this.notificationRepository = notificationRepository;
        this.callerGuard = callerGuard;
    }

    public PagedResponse<NotificationResponse> listForCurrentUser(
            boolean unreadOnly, int page, int size) {
        Paging.validate(page, size);
        Long userId = callerGuard.requireCallerUserId();
        PageRequest pageRequest = PageRequest.of(page, size);
        Page<NotificationResponse> notifications = (unreadOnly
                        ? notificationRepository.findByRecipient_IdAndReadFalseOrderByCreatedAtDescIdDesc(
                                userId, pageRequest)
                        : notificationRepository.findByRecipient_IdOrderByCreatedAtDescIdDesc(
                                userId, pageRequest))
                .map(NotificationResponse::from);
        return PagedResponse.from(notifications);
    }
}
