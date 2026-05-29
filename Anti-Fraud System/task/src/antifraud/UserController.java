package antifraud;

import jakarta.validation.Valid;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.Map;

/** REST endpoints for user registration, listing, deletion, role management, and locking. */
@RestController
@RequestMapping("/api/auth")
public class UserController {

    private final UserService userService;

    public UserController(UserService userService) {
        this.userService = userService;
    }

    /** Registers a new user; returns 409 if the username is already taken. */
    @PostMapping("/user")
    public ResponseEntity<UserResponse> registerUser(@Valid @RequestBody UserRegistrationRequest request) {
        try {
            User user = userService.registerUser(request);
            return ResponseEntity.status(HttpStatus.CREATED).body(new UserResponse(user));
        } catch (DataIntegrityViolationException e) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Username already exists");
        }
    }

    /** Returns all registered users sorted by ID ascending. */
    @GetMapping("/list")
    public ResponseEntity<List<UserResponse>> listUsers() {
        List<UserResponse> users = userService.listUsers().stream()
                .map(UserResponse::new)
                .toList();
        return ResponseEntity.ok(users);
    }

    /** Deletes the specified user; returns 404 if not found. */
    @DeleteMapping("/user/{username}")
    public ResponseEntity<Map<String, String>> deleteUser(@PathVariable String username) {
        String deleted = userService.deleteUser(username);
        return ResponseEntity.ok(Map.of(
                "username", deleted,
                "status", "Deleted successfully!"
        ));
    }

    /** Changes a user's role (MERCHANT or SUPPORT only); ADMINISTRATOR role cannot be assigned. */
    @PutMapping("/role")
    public ResponseEntity<UserResponse> changeRole(@RequestBody RoleChangeRequest request) {
        User user = userService.changeRole(request.getUsername(), request.getRole());
        return ResponseEntity.ok(new UserResponse(user));
    }

    /** Locks or unlocks a user; ADMINISTRATOR cannot be locked. */
    @PutMapping("/access")
    public ResponseEntity<Map<String, String>> updateAccess(@RequestBody LockRequest request) {
        String status = userService.updateAccess(request.getUsername(), request.getOperation());
        return ResponseEntity.ok(Map.of("status", status));
    }
}
