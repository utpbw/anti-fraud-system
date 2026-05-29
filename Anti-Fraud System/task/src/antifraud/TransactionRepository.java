package antifraud;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import java.time.LocalDateTime;
import java.util.List;

/** Supports correlation queries, history listing, and feedback lookups. */
public interface TransactionRepository extends JpaRepository<TransactionRecord, Long> {

    List<TransactionRecord> findAllByOrderByIdAsc();

    List<TransactionRecord> findByNumberOrderByIdAsc(String number);

    @Query("SELECT COUNT(DISTINCT t.ip) FROM TransactionRecord t " +
           "WHERE t.number = :number AND t.ip <> :ip " +
           "AND t.date > :start AND t.date <= :end")
    long countDistinctIpsExcluding(
            @Param("number") String number,
            @Param("ip") String ip,
            @Param("start") LocalDateTime start,
            @Param("end") LocalDateTime end);

    @Query("SELECT COUNT(DISTINCT t.region) FROM TransactionRecord t " +
           "WHERE t.number = :number AND t.region <> :region " +
           "AND t.date > :start AND t.date <= :end")
    long countDistinctRegionsExcluding(
            @Param("number") String number,
            @Param("region") String region,
            @Param("start") LocalDateTime start,
            @Param("end") LocalDateTime end);
}
