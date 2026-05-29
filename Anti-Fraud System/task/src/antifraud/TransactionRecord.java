package antifraud;

import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.persistence.*;
import java.time.LocalDateTime;

/** Persisted transaction event with validation result and optional SUPPORT feedback. */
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

    @Column(nullable = false)
    private String result = "";

    @Column(nullable = false)
    private String feedback = "";

    /** Exposed as "transactionId" in JSON to match the API contract. */
    @JsonProperty("transactionId")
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

    public String getResult() { return result; }
    public void setResult(String result) { this.result = result; }

    public String getFeedback() { return feedback; }
    public void setFeedback(String feedback) { this.feedback = feedback; }
}
