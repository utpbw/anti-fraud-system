package antifraud;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

/** Represents an incoming transaction request body. */
public class Transaction {

    @NotNull
    @Min(1)
    private Long amount;

    @NotBlank
    private String ip;

    @NotBlank
    private String number;

    public Long getAmount() { return amount; }
    public void setAmount(Long amount) { this.amount = amount; }

    public String getIp() { return ip; }
    public void setIp(String ip) { this.ip = ip; }

    public String getNumber() { return number; }
    public void setNumber(String number) { this.number = number; }
}
