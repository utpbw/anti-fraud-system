package antifraud;

import jakarta.persistence.*;

/** Persisted stolen card number (16-digit, Luhn-valid). */
@Entity
public class StolenCard {

    @Id
    @GeneratedValue(strategy = GenerationType.AUTO)
    private Long id;

    @Column(unique = true, nullable = false)
    private String number;

    public Long getId() { return id; }

    public String getNumber() { return number; }
    public void setNumber(String number) { this.number = number; }
}
