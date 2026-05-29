package antifraud;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;

/** Handles user persistence and implements Spring Security's UserDetailsService. */
@Service
public class UserService implements UserDetailsService {

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;

    public UserService(UserRepository userRepository, PasswordEncoder passwordEncoder) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
    }

    @Override
    public UserDetails loadUserByUsername(String username) throws UsernameNotFoundException {
        User user = userRepository.findByUsernameIgnoreCase(username)
                .orElseThrow(() -> new UsernameNotFoundException("User not found: " + username));
        return org.springframework.security.core.userdetails.User
                .withUsername(user.getUsername())
                .password(user.getPassword())
                .roles(user.getRole())
                .accountLocked(user.isLocked())
                .build();
    }

    /**
     * Registers a new user. The first user becomes ADMINISTRATOR (unlocked);
     * all subsequent users become MERCHANT (locked by default).
     */
    @Transactional
    public User registerUser(UserRegistrationRequest request) {
        boolean isFirstUser = userRepository.count() == 0;
        User user = new User();
        user.setName(request.getName());
        user.setUsername(request.getUsername().toLowerCase());
        user.setPassword(passwordEncoder.encode(request.getPassword()));
        user.setRole(isFirstUser ? "ADMINISTRATOR" : "MERCHANT");
        user.setLocked(!isFirstUser);
        return userRepository.save(user);
    }

    /** Returns all users ordered by ID ascending. */
    public List<User> listUsers() {
        return userRepository.findAllByOrderByIdAsc();
    }

    /** Deletes the user identified by username (case-insensitive); throws 404 if not found. */
    public String deleteUser(String username) {
        User user = userRepository.findByUsernameIgnoreCase(username)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "User not found"));
        userRepository.delete(user);
        return user.getUsername();
    }

    /**
     * Changes role for a user; only MERCHANT and SUPPORT may be assigned.
     * Returns 404 if not found, 400 if role is invalid, 409 if already assigned.
     */
    @Transactional
    public User changeRole(String username, String role) {
        if (!role.equals("MERCHANT") && !role.equals("SUPPORT")) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Role must be MERCHANT or SUPPORT");
        }
        User user = userRepository.findByUsernameIgnoreCase(username)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "User not found"));
        if (user.getRole().equals(role)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Role already assigned");
        }
        user.setRole(role);
        return userRepository.save(user);
    }

    /**
     * Locks or unlocks a user. ADMINISTRATOR cannot be locked.
     * Returns 404 if not found, 400 if attempting to lock ADMINISTRATOR.
     */
    @Transactional
    public String updateAccess(String username, String operation) {
        User user = userRepository.findByUsernameIgnoreCase(username)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "User not found"));
        if ("ADMINISTRATOR".equals(user.getRole())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Cannot lock ADMINISTRATOR");
        }
        boolean lock = "LOCK".equalsIgnoreCase(operation);
        user.setLocked(lock);
        userRepository.save(user);
        return "User " + user.getUsername() + (lock ? " locked!" : " unlocked!");
    }
}
