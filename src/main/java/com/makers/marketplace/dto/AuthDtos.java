package com.makers.marketplace.dto;

import com.makers.marketplace.domain.Role;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public class AuthDtos {

    public record RegisterRequest(
            @Email(message = "Valid email is required")
            @NotBlank(message = "Email is required")
            String email,

            @NotBlank(message = "Password is required")
            @Size(min = 6, max = 100, message = "Password must be between 6 and 100 characters")
            String password,

            @NotBlank(message = "Full name is required")
            @Size(max = 120, message = "Full name must be at most 120 characters")
            String fullName,

            @Size(max = 120, message = "Store name must be at most 120 characters")
            String storeName,

            @NotNull(message = "Role is required (SHOPPER or SELLER)")
            Role role
    ) {}

    public record LoginRequest(
            @Email(message = "Valid email is required")
            @NotBlank(message = "Email is required")
            String email,

            @NotBlank(message = "Password is required")
            String password
    ) {}

    public record UserResponse(
            Long id,
            String email,
            String fullName,
            String storeName,
            Role role
    ) {}

    public record AuthResponse(
            String token,
            String tokenType,
            UserResponse user
    ) {}
}
