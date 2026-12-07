
package com.tripwarroom.tripplanner.service;

import com.tripwarroom.tripplanner.entity.SystemRole;
import com.tripwarroom.tripplanner.entity.User;
import com.tripwarroom.tripplanner.repository.UserRepository;

import org.springframework.security.crypto.password.PasswordEncoder;
import java.math.BigDecimal;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class UserService {

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;

    public UserService(
            UserRepository userRepository,
            PasswordEncoder passwordEncoder) {

        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
    }

    // Register a normal application user.
    @Transactional
    public User registerUser(
            String fullName,
            String email,
            String password) {

        String normalizedEmail = email.trim().toLowerCase();

        // Check whether email already exists.
        if (userRepository.existsByEmail(normalizedEmail)) {
            throw new IllegalArgumentException(
                    "Email already registered"
            );
        }

        // Create a new user.
        User user = new User();

        user.setFullName(fullName.trim());
        user.setEmail(normalizedEmail);

        // Public registration always creates a normal USER.
        user.setSystemRole(SystemRole.USER);

        // Hash the password before storing it.
        user.setPasswordHash(passwordEncoder.encode(password));

        // Save user in PostgreSQL.
        return userRepository.save(user);
    }

    // Authenticate an existing user.
    @Transactional(readOnly = true)
    public User loginUser(String email, String password) {

        String normalizedEmail = email.trim().toLowerCase();

        // Find user using email.
        User user = userRepository.findByEmail(normalizedEmail)
                .orElseThrow(() ->
                        new IllegalArgumentException(
                                "Invalid email or password"
                        )
                );

        // Check entered password against stored BCrypt hash.
        if (!passwordEncoder.matches(
                password,
                user.getPasswordHash())) {

            throw new IllegalArgumentException(
                    "Invalid email or password"
            );
        }

        return user;
    }

    @Transactional
    public User updateBudgetCeiling(String email, BigDecimal budgetCeiling) {

        if (budgetCeiling != null &&
                budgetCeiling.compareTo(BigDecimal.ZERO) <= 0) {
            throw new IllegalArgumentException(
                    "Budget ceiling must be greater than zero"
            );
        }

        String normalizedEmail = email.trim().toLowerCase();

        User user = userRepository.findByEmail(normalizedEmail)
                .orElseThrow(() -> new IllegalArgumentException(
                        "User not found"
                ));

        user.setBudgetCeiling(budgetCeiling);

        return userRepository.save(user);
    }

    @Transactional(readOnly = true)
    public BigDecimal getBudgetCeiling(String email) {

        String normalizedEmail = email.trim().toLowerCase();

        User user = userRepository.findByEmail(normalizedEmail)
                .orElseThrow(() -> new IllegalArgumentException(
                        "User not found"
                ));

        return user.getBudgetCeiling();
    }}
