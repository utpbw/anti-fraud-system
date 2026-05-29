package antifraud;

import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Handles transaction validation requests. */
@RestController
@RequestMapping("/api/antifraud")
public class TransactionController {

    /**
     * Evaluates a transaction amount against fixed heuristic thresholds
     * and returns ALLOWED, MANUAL_PROCESSING, or PROHIBITED.
     */
    @PostMapping("/transaction")
    public ResponseEntity<TransactionResult> processTransaction(
            @Valid @RequestBody Transaction transaction) {

        long amount = transaction.getAmount();
        String result;
        if (amount <= 200) {
            result = "ALLOWED";
        } else if (amount <= 1500) {
            result = "MANUAL_PROCESSING";
        } else {
            result = "PROHIBITED";
        }
        return ResponseEntity.ok(new TransactionResult(result));
    }
}
