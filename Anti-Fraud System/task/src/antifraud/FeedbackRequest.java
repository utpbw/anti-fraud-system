package antifraud;

/** Incoming payload for the feedback endpoint. */
public class FeedbackRequest {

    private Long transactionId;
    private String feedback;

    public Long getTransactionId() { return transactionId; }
    public void setTransactionId(Long transactionId) { this.transactionId = transactionId; }

    public String getFeedback() { return feedback; }
    public void setFeedback(String feedback) { this.feedback = feedback; }
}
