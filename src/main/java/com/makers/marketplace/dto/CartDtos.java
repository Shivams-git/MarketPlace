package com.makers.marketplace.dto;

import com.makers.marketplace.domain.ProductStatus;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

import java.math.BigDecimal;
import java.util.List;

public class CartDtos {

    public record AddCartItemRequest(
            @NotNull(message = "Product ID is required")
            Long productId,

            @Min(value = 1, message = "Quantity must be at least 1")
            int quantity
    ) {}

    public record UpdateCartItemRequest(
            @Min(value = 1, message = "Quantity must be at least 1")
            int quantity
    ) {}

    public record CartItemResponse(
            Long itemId,
            Long productId,
            Long sellerId,
            String sellerStoreName,
            String productTitle,
            String photoUrl,
            BigDecimal unitPrice,
            int quantity,
            BigDecimal lineTotal,
            int availableStock,
            ProductStatus productStatus
    ) {}

    public record CartResponse(
            Long cartId,
            List<CartItemResponse> items,
            BigDecimal totalAmount,
            List<Long> sellerIds
    ) {}
}
