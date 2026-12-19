// (c) Copyright 2025 by Muczynski
package com.muczynski.library.controller;

import com.muczynski.library.domain.User;
import com.muczynski.library.dto.CurrentUserDto;
import com.muczynski.library.dto.LoginRequestDto;
import com.muczynski.library.repository.UserRepository;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/**
 * Controller for authentication endpoints (login, logout, current user).
 * Handles form-based authentication for the React frontend.
 */
@RestController
@RequestMapping("/api/auth")
public class AuthController {

    private static final Logger logger = LoggerFactory.getLogger(AuthController.class);

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    /**
     * Login endpoint for React frontend.
     * Accepts username and SHA-256 hashed password.
     */
    @PostMapping("/login")
    public ResponseEntity<CurrentUserDto> login(@RequestBody LoginRequestDto loginRequest,
                                                 HttpServletRequest request,
                                                 HttpServletResponse response) {
        // Find user by username with local password (not SSO-only)
        // Use list-based query to handle potential duplicates gracefully
        List<User> users = userRepository.findAllByUsernameWithPasswordOrderByIdAsc(loginRequest.getUsername());

        if (users.isEmpty()) {
            throw new RuntimeException("Invalid username or password");
        }

        User user = users.get(0); // Select the one with the lowest ID
        if (users.size() > 1) {
            logger.warn("Found {} duplicate users with username '{}' and local passwords. Using user with lowest ID: {}. " +
                       "Consider cleaning up duplicate entries in the database.",
                       users.size(), loginRequest.getUsername(), user.getId());
        }

        // Verify password
        // Frontend sends SHA-256 hash, database stores BCrypt(SHA-256(password))
        if (!passwordEncoder.matches(loginRequest.getPassword(), user.getPassword())) {
            throw new RuntimeException("Invalid username or password");
        }

        // Create authentication token using user ID as principal (not username)
        // This makes user lookup by ID instead of username, avoiding duplicates
        // Use SimpleGrantedAuthority (a concrete class, not a lambda) so the session
        // can be deserialized in both JVM and GraalVM native image.
        UsernamePasswordAuthenticationToken authToken =
            new UsernamePasswordAuthenticationToken(
                user.getId().toString(),
                null,
                user.getAuthorities().stream()
                    .map(authority -> new org.springframework.security.core.authority.SimpleGrantedAuthority(authority.getName()))
                    .collect(java.util.stream.Collectors.toList())
            );

        // Set authentication in security context
        SecurityContextHolder.getContext().setAuthentication(authToken);

        // Save to session
        request.getSession().setAttribute(
            HttpSessionSecurityContextRepository.SPRING_SECURITY_CONTEXT_KEY,
            SecurityContextHolder.getContext()
        );

        return ResponseEntity.ok(toCurrentUserDto(user));
    }

    /**
     * Logout endpoint for React frontend.
     */
    @PostMapping("/logout")
    public ResponseEntity<Void> logout(HttpServletRequest request) {
        SecurityContextHolder.clearContext();
        request.getSession().invalidate();
        return ResponseEntity.ok().build();
    }

    /**
     * Get current authenticated user info.
     * Works for both local (username/password) and OAuth (Google SSO) authentication.
     * The authentication principal name is always the database user ID.
     */
    @GetMapping("/me")
    public ResponseEntity<CurrentUserDto> getCurrentUser(Authentication authentication) {
        if (authentication == null || !authentication.isAuthenticated()) {
            return ResponseEntity.status(401).build();
        }

        // The principal name is always the database user ID (set during login/OAuth)
        Long userId = Long.parseLong(authentication.getName());
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new RuntimeException("User not found"));

        return ResponseEntity.ok(toCurrentUserDto(user));
    }

    private CurrentUserDto toCurrentUserDto(User user) {
        CurrentUserDto currentUser = new CurrentUserDto();
        currentUser.setId(user.getId());
        currentUser.setUsername(user.getUsername());
        currentUser.setAuthority(user.getHighestAuthority());
        currentUser.setSsoSubjectId(user.getSsoSubjectId());
        currentUser.setCreatedAt(user.getCreatedAt());
        currentUser.setReceiveEmails(user.isReceiveEmails());
        return currentUser;
    }
}
