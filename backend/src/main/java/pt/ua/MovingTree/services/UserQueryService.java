package pt.ua.MovingTree.services;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import pt.ua.MovingTree.dtos.PagedResponse;
import pt.ua.MovingTree.dtos.UserFilter;
import pt.ua.MovingTree.dtos.UserResponse;
import pt.ua.MovingTree.entities.AppUser;
import pt.ua.MovingTree.exceptions.UserNotFoundException;
import pt.ua.MovingTree.repositories.AppUserRepository;
import pt.ua.MovingTree.repositories.AppUserSpecifications;
import pt.ua.MovingTree.security.CallerGuard;

@Service
@Transactional(readOnly = true)
public class UserQueryService {
    public static final int MAX_PAGE_SIZE = Paging.MAX_PAGE_SIZE;

    private final AppUserRepository userRepository;
    private final CallerGuard callerGuard;

    public UserQueryService(AppUserRepository userRepository, CallerGuard callerGuard) {
        this.userRepository = userRepository;
        this.callerGuard = callerGuard;
    }

    public PagedResponse<UserResponse> list(int page, int size, UserFilter filter) {
        Paging.validate(page, size);
        Long municipalityId = callerGuard.requireMunicipalAdministrator();
        Page<AppUser> users = userRepository.findAll(
                AppUserSpecifications.forListing(municipalityId, filter),
                PageRequest.of(page, size, Sort.by("id")));
        return PagedResponse.from(users.map(UserResponse::from));
    }

    public UserResponse getById(long id) {
        Long municipalityId = callerGuard.requireMunicipalAdministrator();
        return userRepository.findByMunicipality_IdAndId(municipalityId, id)
                .map(UserResponse::from)
                .orElseThrow(UserNotFoundException::new);
    }
}
