package antifraud;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import java.time.LocalDateTime;

/** Represents an incoming transaction request body. */
public class Transaction {

    @NotNull
    @Min(1)
    private Long amount;

    @NotBlank
    private String ip;

    @NotBlank
    private String number;

    @NotBlank
    @Pattern(regexp = "^(EAP|ECA|HIC|LAC|MENA|SA|SSA)$")
    private String region;

    @NotNull
    private LocalDateTime date;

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
