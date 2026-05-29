package antifraud;

/** Public view of a user account — omits the password. */
public class UserResponse {

    private final Long id;
    private final String name;
    private final String username;
    private final String role;

    public UserResponse(User user) {
        this.id = user.getId();
        this.name = user.getName();
        this.username = user.getUsername();
        this.role = user.getRole();
    }

    public Long getId() { return id; }
    public String getName() { return name; }
    public String getUsername() { return username; }
    public String getRole() { return role; }
}
