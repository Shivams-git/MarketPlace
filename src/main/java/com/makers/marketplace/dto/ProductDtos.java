package com.makers.marketplace.dto;

import com.makers.marketplace.domain.ProductStatus;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.Instant;

public class ProductDtos {

    public record ProductCreateRequest(
            @NotBlank(message = "Title is required")
            @Size(max = 160, message = "Title must be at most 160 characters")
            String title,

            @NotBlank(message = "Description is required")
            @Size(max = 2000, message = "Description must be at most 2000 characters")
            String description,

            @NotBlank(message = "Category is required")
            @Size(max = 80, message = "Category must be at most 80 characters")
            String category,

            @NotNull(message = "Price is required")
            @DecimalMin(value = "0.01", message = "Price must be greater than 0")
            BigDecimal price,

            @NotNull(message = "Stock quantity is required")
            @Min(value = 0, message = "Stock quantity cannot be negative")
            Integer stockQuantity,

            @Size(max = 500, message = "Photo URL must be at most 500 characters")
            String photoUrl,

            ProductStatus status
    ) {}

    public record ProductUpdateRequest(
            @NotBlank(message = "Title is required")
            @Size(max = 160, message = "Title must be at most 160 characters")
            String title,

            @NotBlank(message = "Description is required")
            @Size(max = 2000, message = "Description must be at most 2000 characters")
            String description,

            @NotBlank(message = "Category is required")
            @Size(max = 80, message = "Category must be at most 80 characters")
            String category,

            @NotNull(message = "Price is required")
            @DecimalMin(value = "0.01", message = "Price must be greater than 0")
            BigDecimal price,

            @NotNull(message = "Stock quantity is required")
            @Min(value = 0, message = "Stock quantity cannot be negative")
            Integer stockQuantity,

            @Size(max = 500, message = "Photo URL must be at most 500 characters")
            String photoUrl
    ) {}

    public record ProductStatusRequest(
            @NotNull(message = "Status is required")
            ProductStatus status
    ) {}

    public record ProductResponse(
            Long id,
            Long sellerId,
            String sellerName,
            String sellerStoreName,
            String title,
            String description,
            String category,
            BigDecimal price,
            int stockQuantity,
            String photoUrl,
            ProductStatus status,
            Instant createdAt,
            Instant updatedAt
    ) {}
}
