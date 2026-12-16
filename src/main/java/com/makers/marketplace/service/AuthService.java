package com.makers.marketplace.service;

import com.makers.marketplace.domain.Role;
import com.makers.marketplace.domain.User;
import com.makers.marketplace.dto.AuthDtos.*;
import com.makers.marketplace.exception.BadRequestException;
import com.makers.marketplace.exception.ConflictException;
import com.makers.marketplace.exception.ResourceNotFoundException;
import com.makers.marketplace.repository.UserRepository;
import com.makers.marketplace.security.AuthenticatedUser;
import com.makers.marketplace.security.JwtService;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AuthService {

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final AuthenticationManager authenticationManager;
    private final JwtService jwtService;

    public AuthService(UserRepository userRepository,
                       PasswordEncoder passwordEncoder,
                       AuthenticationManager authenticationManager,
                       JwtService jwtService) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.authenticationManager = authenticationManager;
        this.jwtService = jwtService;
    }

    @Transactional
    public AuthResponse register(RegisterRequest request) {
        String normalizedEmail = request.email().toLowerCase().trim();
        if (userRepository.existsByEmailIgnoreCase(normalizedEmail)) {
            throw new ConflictException("EMAIL_ALREADY_EXISTS", "An account with this email already exists");
        }
        if (request.role() == Role.SELLER && (request.storeName() == null || request.storeName().isBlank())) {
            throw new BadRequestException("Store name is required when registering as a SELLER");
        }

        User user = new User(
                normalizedEmail,
                passwordEncoder.encode(request.password()),
                request.fullName(),
                request.role() == Role.SELLER ? request.storeName() : null,
                request.role()
        );
        user = userRepository.save(user);

        AuthenticatedUser principal = new AuthenticatedUser(user);
        String token = jwtService.generateToken(principal);
        return new AuthResponse(token, "Bearer", toUserResponse(user));
    }

    public AuthResponse login(LoginRequest request) {
        Authentication authentication = authenticationManager.authenticate(
                new UsernamePasswordAuthenticationToken(request.email().toLowerCase().trim(), request.password()));
        AuthenticatedUser principal = (AuthenticatedUser) authentication.getPrincipal();
        String token = jwtService.generateToken(principal);
        UserResponse userResponse = new UserResponse(
                principal.getId(),
                principal.getEmail(),
                principal.getFullName(),
                principal.getStoreName(),
                principal.getRole()
        );
        return new AuthResponse(token, "Bearer", userResponse);
    }

    @Transactional(readOnly = true)
    public UserResponse getProfile(Long userId) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found"));
        return toUserResponse(user);
    }

    public static UserResponse toUserResponse(User user) {
        return new UserResponse(
                user.getId(),
                user.getEmail(),
                user.getFullName(),
                user.getStoreName(),
                user.getRole()
        );
    }
}
