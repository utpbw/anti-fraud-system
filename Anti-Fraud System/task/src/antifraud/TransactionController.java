package antifraud;

import jakarta.validation.Valid;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDateTime;
import java.util.*;

/** Handles transaction validation, blacklist management, history, and feedback endpoints. */
@RestController
@RequestMapping("/api/antifraud")
public class TransactionController {

    private static final Set<String> VALID_RESULTS =
            Set.of("ALLOWED", "MANUAL_PROCESSING", "PROHIBITED");

    private final SuspiciousIpRepository suspiciousIpRepository;
    private final StolenCardRepository stolenCardRepository;
    private final TransactionRepository transactionRepository;
    private final TransactionLimitsRepository limitsRepository;

    public TransactionController(SuspiciousIpRepository suspiciousIpRepository,
                                 StolenCardRepository stolenCardRepository,
                                 TransactionRepository transactionRepository,
                                 TransactionLimitsRepository limitsRepository) {
        this.suspiciousIpRepository = suspiciousIpRepository;
        this.stolenCardRepository = stolenCardRepository;
        this.transactionRepository = transactionRepository;
        this.limitsRepository = limitsRepository;
    }

    // ── Transaction validation ───────────────────────────────────────────────

    /**
     * Validates a transaction against dynamic limits, blacklists, and
     * correlation rules; persists the record with its result for history.
     */
    @PostMapping("/transaction")
    @Transactional
    public ResponseEntity<TransactionResult> processTransaction(
            @Valid @RequestBody Transaction transaction) {

        if (!ValidationUtils.isValidIp(transaction.getIp())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid IP address");
        }
        if (!ValidationUtils.isValidCardNumber(transaction.getNumber())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid card number");
        }

        TransactionLimits limits = getLimits();
        List<String> prohibitedReasons = new ArrayList<>();
        List<String> manualReasons = new ArrayList<>();

        long amount = transaction.getAmount();
        if (amount > limits.getMaxManual()) {
            prohibitedReasons.add("amount");
        } else if (amount > limits.getMaxAllowed()) {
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
        record.setResult(result.getResult());
        transactionRepository.save(record);

        return ResponseEntity.ok(result);
    }

    // ── Feedback ─────────────────────────────────────────────────────────────

    /**
     * Records SUPPORT feedback for a transaction and adjusts the fraud-detection
     * limits following the feedback table (increase/decrease rules).
     */
    @PutMapping("/transaction")
    @Transactional
    public ResponseEntity<TransactionRecord> addFeedback(@RequestBody FeedbackRequest request) {
        if (request.getFeedback() == null || !VALID_RESULTS.contains(request.getFeedback())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid feedback value");
        }

        TransactionRecord tr = transactionRepository.findById(request.getTransactionId())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND,
                        "Transaction not found"));

        if (!tr.getFeedback().isEmpty()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Feedback already set");
        }

        if (tr.getResult().equals(request.getFeedback())) {
            throw new ResponseStatusException(HttpStatus.UNPROCESSABLE_ENTITY,
                    "Feedback matches transaction result");
        }

        updateLimits(tr.getResult(), request.getFeedback(), tr.getAmount());

        tr.setFeedback(request.getFeedback());
        transactionRepository.save(tr);
        return ResponseEntity.ok(tr);
    }

    // ── History ───────────────────────────────────────────────────────────────

    /** Returns all transaction history sorted by ID ascending. */
    @GetMapping("/history")
    public ResponseEntity<List<TransactionRecord>> getHistory() {
        return ResponseEntity.ok(transactionRepository.findAllByOrderByIdAsc());
    }

    /** Returns transaction history for a specific card number, sorted by ID ascending. */
    @GetMapping("/history/{number}")
    public ResponseEntity<List<TransactionRecord>> getHistoryByCard(
            @PathVariable String number) {
        if (!ValidationUtils.isValidCardNumber(number)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid card number");
        }
        List<TransactionRecord> records = transactionRepository.findByNumberOrderByIdAsc(number);
        if (records.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "No transactions found");
        }
        return ResponseEntity.ok(records);
    }

    // ── Suspicious IP blacklist ───────────────────────────────────────────────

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

    @GetMapping("/suspicious-ip")
    public ResponseEntity<List<SuspiciousIp>> getSuspiciousIps() {
        return ResponseEntity.ok(suspiciousIpRepository.findAllByOrderByIdAsc());
    }

    // ── Stolen card blacklist ─────────────────────────────────────────────────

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

    @GetMapping("/stolencard")
    public ResponseEntity<List<StolenCard>> getStolenCards() {
        return ResponseEntity.ok(stolenCardRepository.findAllByOrderByIdAsc());
    }

    // ── Helpers ───────────────────────────────────────────────────────────────

    private TransactionLimits getLimits() {
        return limitsRepository.findById(1L)
                .orElseGet(() -> limitsRepository.save(new TransactionLimits()));
    }

    /** Adjusts maxAllowed/maxManual based on the feedback table. */
    private void updateLimits(String result, String feedback, long amount) {
        TransactionLimits limits = getLimits();
        switch (result + ":" + feedback) {
            case "ALLOWED:MANUAL_PROCESSING":
                limits.setMaxAllowed(decreased(limits.getMaxAllowed(), amount));
                break;
            case "ALLOWED:PROHIBITED":
                limits.setMaxAllowed(decreased(limits.getMaxAllowed(), amount));
                limits.setMaxManual(decreased(limits.getMaxManual(), amount));
                break;
            case "MANUAL_PROCESSING:ALLOWED":
                limits.setMaxAllowed(increased(limits.getMaxAllowed(), amount));
                break;
            case "MANUAL_PROCESSING:PROHIBITED":
                limits.setMaxManual(decreased(limits.getMaxManual(), amount));
                break;
            case "PROHIBITED:ALLOWED":
                limits.setMaxAllowed(increased(limits.getMaxAllowed(), amount));
                limits.setMaxManual(increased(limits.getMaxManual(), amount));
                break;
            case "PROHIBITED:MANUAL_PROCESSING":
                limits.setMaxManual(increased(limits.getMaxManual(), amount));
                break;
        }
        limitsRepository.save(limits);
    }

    private static long increased(long current, long amount) {
        return (long) Math.ceil(0.8 * current + 0.2 * amount);
    }

    private static long decreased(long current, long amount) {
        return (long) Math.ceil(0.8 * current - 0.2 * amount);
    }
}
