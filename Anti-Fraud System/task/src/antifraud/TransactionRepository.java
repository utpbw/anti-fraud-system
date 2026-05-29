package antifraud;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import java.time.LocalDateTime;

/** Supports correlation-rule queries over the transaction history. */
public interface TransactionRepository extends JpaRepository<TransactionRecord, Long> {

    /**
     * Counts distinct IP addresses for the given card in the time window,
     * excluding the IP of the transaction under review.
     */
    @Query("SELECT COUNT(DISTINCT t.ip) FROM TransactionRecord t " +
           "WHERE t.number = :number AND t.ip <> :ip " +
           "AND t.date > :start AND t.date <= :end")
    long countDistinctIpsExcluding(
            @Param("number") String number,
            @Param("ip") String ip,
            @Param("start") LocalDateTime start,
            @Param("end") LocalDateTime end);

    /**
     * Counts distinct regions for the given card in the time window,
     * excluding the region of the transaction under review.
     */
    @Query("SELECT COUNT(DISTINCT t.region) FROM TransactionRecord t " +
           "WHERE t.number = :number AND t.region <> :region " +
           "AND t.date > :start AND t.date <= :end")
    long countDistinctRegionsExcluding(
            @Param("number") String number,
            @Param("region") String region,
            @Param("start") LocalDateTime start,
            @Param("end") LocalDateTime end);
}
