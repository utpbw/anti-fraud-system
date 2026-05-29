package antifraud;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.Optional;

/** Provides lookup and ordered listing for the suspicious IP blacklist. */
public interface SuspiciousIpRepository extends JpaRepository<SuspiciousIp, Long> {
    Optional<SuspiciousIp> findByIp(String ip);
    List<SuspiciousIp> findAllByOrderByIdAsc();
}
