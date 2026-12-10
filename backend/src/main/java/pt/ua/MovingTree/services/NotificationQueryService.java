package pt.ua.MovingTree.services;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import pt.ua.MovingTree.dtos.NotificationResponse;
import pt.ua.MovingTree.dtos.PagedResponse;
import pt.ua.MovingTree.exceptions.InvalidPagingException;
import pt.ua.MovingTree.repositories.NotificationRepository;
import pt.ua.MovingTree.security.CallerGuard;

@Service
@Transactional(readOnly = true)
public class NotificationQueryService {
    public static final int MAX_PAGE_SIZE = 100;

    private final NotificationRepository notificationRepository;
    private final CallerGuard callerGuard;

    public NotificationQueryService(
            NotificationRepository notificationRepository, CallerGuard callerGuard) {
        this.notificationRepository = notificationRepository;
        this.callerGuard = callerGuard;
    }

    public PagedResponse<NotificationResponse> listForCurrentUser(
            boolean unreadOnly, int page, int size) {
        if (page < 0) {
            throw new InvalidPagingException("page must be greater than or equal to 0");
        }
        if (size < 1 || size > MAX_PAGE_SIZE) {
            throw new InvalidPagingException("size must be between 1 and " + MAX_PAGE_SIZE);
        }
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
