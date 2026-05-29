package antifraud;

import jakarta.validation.Valid;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;

/** Handles transaction validation and the suspicious-IP / stolen-card blacklist endpoints. */
@RestController
@RequestMapping("/api/antifraud")
public class TransactionController {

    private final SuspiciousIpRepository suspiciousIpRepository;
    private final StolenCardRepository stolenCardRepository;

    public TransactionController(SuspiciousIpRepository suspiciousIpRepository,
                                 StolenCardRepository stolenCardRepository) {
        this.suspiciousIpRepository = suspiciousIpRepository;
        this.stolenCardRepository = stolenCardRepository;
    }

    /**
     * Evaluates a transaction against amount thresholds, the suspicious-IP blacklist,
     * and the stolen-card blacklist; returns all contributing reasons sorted alphabetically.
     */
    @PostMapping("/transaction")
    public ResponseEntity<TransactionResult> processTransaction(
            @Valid @RequestBody Transaction transaction) {

        if (!ValidationUtils.isValidIp(transaction.getIp())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid IP address");
        }
        if (!ValidationUtils.isValidCardNumber(transaction.getNumber())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid card number");
        }

        List<String> prohibitedReasons = new ArrayList<>();
        List<String> manualReasons = new ArrayList<>();

        long amount = transaction.getAmount();
        if (amount > 1500) {
            prohibitedReasons.add("amount");
        } else if (amount > 200) {
            manualReasons.add("amount");
        }

        if (suspiciousIpRepository.findByIp(transaction.getIp()).isPresent()) {
            prohibitedReasons.add("ip");
        }

        if (stolenCardRepository.findByNumber(transaction.getNumber()).isPresent()) {
            prohibitedReasons.add("card-number");
        }

        Collections.sort(prohibitedReasons);
        Collections.sort(manualReasons);

        if (!prohibitedReasons.isEmpty()) {
            return ResponseEntity.ok(new TransactionResult("PROHIBITED",
                    String.join(", ", prohibitedReasons)));
        } else if (!manualReasons.isEmpty()) {
            return ResponseEntity.ok(new TransactionResult("MANUAL_PROCESSING",
                    String.join(", ", manualReasons)));
        } else {
            return ResponseEntity.ok(new TransactionResult("ALLOWED", "none"));
        }
    }

    // ── Suspicious IP blacklist ──────────────────────────────────────────────

    /** Adds an IPv4 address to the suspicious-IP blacklist. */
    @PostMapping("/suspicious-ip")
    public ResponseEntity<SuspiciousIp> addSuspiciousIp(@RequestBody SuspiciousIp request) {
        if (!ValidationUtils.isValidIp(request.getIp())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid IP address");
        }
        try {
            SuspiciousIp saved = suspiciousIpRepository.save(request);
            return ResponseEntity.ok(saved);
        } catch (DataIntegrityViolationException e) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "IP already blacklisted");
        }
    }

    /** Removes an IPv4 address from the suspicious-IP blacklist. */
    @DeleteMapping("/suspicious-ip/{ip}")
    public ResponseEntity<Map<String, String>> deleteSuspiciousIp(@PathVariable String ip) {
        if (!ValidationUtils.isValidIp(ip)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid IP address");
        }
        SuspiciousIp entry = suspiciousIpRepository.findByIp(ip)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "IP not found"));
        suspiciousIpRepository.delete(entry);
        return ResponseEntity.ok(Map.of("status", "IP " + ip + " successfully removed!"));
    }

    /** Returns all blacklisted IPs sorted by ID ascending. */
    @GetMapping("/suspicious-ip")
    public ResponseEntity<List<SuspiciousIp>> getSuspiciousIps() {
        return ResponseEntity.ok(suspiciousIpRepository.findAllByOrderByIdAsc());
    }

    // ── Stolen card blacklist ────────────────────────────────────────────────

    /** Adds a card number (Luhn-validated) to the stolen-card blacklist. */
    @PostMapping("/stolencard")
    public ResponseEntity<StolenCard> addStolenCard(@RequestBody StolenCard request) {
        if (!ValidationUtils.isValidCardNumber(request.getNumber())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid card number");
        }
        try {
            StolenCard saved = stolenCardRepository.save(request);
            return ResponseEntity.ok(saved);
        } catch (DataIntegrityViolationException e) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Card already blacklisted");
        }
    }

    /** Removes a card number from the stolen-card blacklist. */
    @DeleteMapping("/stolencard/{number}")
    public ResponseEntity<Map<String, String>> deleteStolenCard(@PathVariable String number) {
        if (!ValidationUtils.isValidCardNumber(number)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid card number");
        }
        StolenCard entry = stolenCardRepository.findByNumber(number)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Card not found"));
        stolenCardRepository.delete(entry);
        return ResponseEntity.ok(Map.of("status", "Card " + number + " successfully removed!"));
    }

    /** Returns all stolen card numbers sorted by ID ascending. */
    @GetMapping("/stolencard")
    public ResponseEntity<List<StolenCard>> getStolenCards() {
        return ResponseEntity.ok(stolenCardRepository.findAllByOrderByIdAsc());
    }
}
