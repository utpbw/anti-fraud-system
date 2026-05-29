package antifraud;

import org.springframework.data.jpa.repository.JpaRepository;

/** Stores the single TransactionLimits row. */
public interface TransactionLimitsRepository extends JpaRepository<TransactionLimits, Long> {}
