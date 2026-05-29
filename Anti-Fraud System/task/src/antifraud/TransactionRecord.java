package antifraud;

import jakarta.persistence.*;
import java.time.LocalDateTime;

/** Persisted transaction event used for correlation-rule history lookups. */
@Entity
@Table(name = "transaction_history")
public class TransactionRecord {

    @Id
    @GeneratedValue(strategy = GenerationType.AUTO)
    private Long id;

    private Long amount;
    private String ip;
    private String number;
    private String region;
    private LocalDateTime date;

    public Long getId() { return id; }

    public Long getAmount() { return amount; }
    public void setAmount(Long amount) { this.amount = amount; }

    public String getIp() { return ip; }
    public void setIp(String ip) { this.ip = ip; }

    public String getNumber() { return number; }
    public void setNumber(String number) { this.number = number; }

    public String getRegion() { return region; }
    public void setRegion(String region) { this.region = region; }

    public LocalDateTime getDate() { return date; }
    public void setDate(LocalDateTime date) { this.date = date; }
}
