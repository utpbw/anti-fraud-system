package antifraud;

/** Incoming payload for the lock/unlock endpoint. */
public class LockRequest {

    private String username;
    private String operation;

    public String getUsername() { return username; }
    public void setUsername(String username) { this.username = username; }

    public String getOperation() { return operation; }
    public void setOperation(String operation) { this.operation = operation; }
}
