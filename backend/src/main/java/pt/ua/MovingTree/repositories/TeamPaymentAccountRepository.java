package pt.ua.MovingTree.repositories;

import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import pt.ua.MovingTree.entities.TeamPaymentAccount;

public interface TeamPaymentAccountRepository extends JpaRepository<TeamPaymentAccount, Long> {
    Optional<TeamPaymentAccount> findByTeam_Id(Long teamId);
}
