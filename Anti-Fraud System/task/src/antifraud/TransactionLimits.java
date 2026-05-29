package antifraud;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;

/** Singleton row that persists the current ALLOWED and MANUAL_PROCESSING thresholds. */
@Entity
public class TransactionLimits {

    @Id
    private Long id = 1L;

    private long maxAllowed = 200L;
    private long maxManual  = 1500L;

    public Long getId() { return id; }

    public long getMaxAllowed() { return maxAllowed; }
    public void setMaxAllowed(long maxAllowed) { this.maxAllowed = maxAllowed; }

    public long getMaxManual() { return maxManual; }
    public void setMaxManual(long maxManual) { this.maxManual = maxManual; }
}
