package antifraud;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.Optional;

/** Provides lookup and ordered listing for the stolen card blacklist. */
public interface StolenCardRepository extends JpaRepository<StolenCard, Long> {
    Optional<StolenCard> findByNumber(String number);
    List<StolenCard> findAllByOrderByIdAsc();
}
