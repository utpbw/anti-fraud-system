package antifraud;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

/** Represents an incoming transaction request body. */
public class Transaction {

    @NotNull
    @Min(1)
    private Long amount;

    public Long getAmount() {
        return amount;
    }

    public void setAmount(Long amount) {
        this.amount = amount;
    }
}
