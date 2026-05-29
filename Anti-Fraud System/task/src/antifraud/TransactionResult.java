package antifraud;

/** Wraps the transaction validation outcome and the reasons for the decision. */
public class TransactionResult {

    private final String result;
    private final String info;

    public TransactionResult(String result, String info) {
        this.result = result;
        this.info = info;
    }

    public String getResult() { return result; }
    public String getInfo() { return info; }
}
