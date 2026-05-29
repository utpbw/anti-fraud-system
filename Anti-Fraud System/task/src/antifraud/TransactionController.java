package antifraud;

import jakarta.validation.Valid;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDateTime;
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
    private final TransactionRepository transactionRepository;

    public TransactionController(SuspiciousIpRepository suspiciousIpRepository,
                                 StolenCardRepository stolenCardRepository,
                                 TransactionRepository transactionRepository) {
        this.suspiciousIpRepository = suspiciousIpRepository;
        this.stolenCardRepository = stolenCardRepository;
        this.transactionRepository = transactionRepository;
    }

    /**
     * Validates a transaction against amount thresholds, blacklists, and
     * correlation rules (unique IPs / regions in the last hour for the same card).
     * All transactions are persisted regardless of outcome.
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

        LocalDateTime endDate = transaction.getDate();
        LocalDateTime startDate = endDate.minusHours(1);

        long distinctIps = transactionRepository.countDistinctIpsExcluding(
                transaction.getNumber(), transaction.getIp(), startDate, endDate);
        if (distinctIps > 2) {
            prohibitedReasons.add("ip-correlation");
        } else if (distinctIps == 2) {
            manualReasons.add("ip-correlation");
        }

        long distinctRegions = transactionRepository.countDistinctRegionsExcluding(
                transaction.getNumber(), transaction.getRegion(), startDate, endDate);
        if (distinctRegions > 2) {
            prohibitedReasons.add("region-correlation");
        } else if (distinctRegions == 2) {
            manualReasons.add("region-correlation");
        }

        Collections.sort(prohibitedReasons);
        Collections.sort(manualReasons);

        TransactionResult result;
        if (!prohibitedReasons.isEmpty()) {
            result = new TransactionResult("PROHIBITED", String.join(", ", prohibitedReasons));
        } else if (!manualReasons.isEmpty()) {
            result = new TransactionResult("MANUAL_PROCESSING", String.join(", ", manualReasons));
        } else {
            result = new TransactionResult("ALLOWED", "none");
        }

        TransactionRecord record = new TransactionRecord();
        record.setAmount(transaction.getAmount());
        record.setIp(transaction.getIp());
        record.setNumber(transaction.getNumber());
        record.setRegion(transaction.getRegion());
        record.setDate(transaction.getDate());
        transactionRepository.save(record);

        return ResponseEntity.ok(result);
    }

    // ── Suspicious IP blacklist ──────────────────────────────────────────────

    /** Adds an IPv4 address to the suspicious-IP blacklist. */
    @PostMapping("/suspicious-ip")
    public ResponseEntity<SuspiciousIp> addSuspiciousIp(@RequestBody SuspiciousIp request) {
        if (!ValidationUtils.isValidIp(request.getIp())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid IP address");
        }
        try {
            return ResponseEntity.ok(suspiciousIpRepository.save(request));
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
            return ResponseEntity.ok(stolenCardRepository.save(request));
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
