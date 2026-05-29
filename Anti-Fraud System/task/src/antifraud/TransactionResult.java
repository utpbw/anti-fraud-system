package antifraud;

/** Wraps the transaction validation outcome for the API response. */
public class TransactionResult {

    private final String result;

    public TransactionResult(String result) {
        this.result = result;
    }

    public String getResult() {
        return result;
    }
}
