package antifraud;

import jakarta.persistence.*;

/** Persisted blacklisted IPv4 address. */
@Entity
public class SuspiciousIp {

    @Id
    @GeneratedValue(strategy = GenerationType.AUTO)
    private Long id;

    @Column(unique = true, nullable = false)
    private String ip;

    public Long getId() { return id; }

    public String getIp() { return ip; }
    public void setIp(String ip) { this.ip = ip; }
}
