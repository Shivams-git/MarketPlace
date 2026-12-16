package com.makers.marketplace.dto;

import com.makers.marketplace.domain.OrderStatus;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

public class OrderDtos {

    public record CheckoutRequest(
            Long sellerId,

            @NotBlank(message = "Shipping address is required")
            @Size(max = 500, message = "Shipping address must be at most 500 characters")
            String shippingAddress,

            @Size(max = 100, message = "Payment token must be at most 100 characters")
            String paymentToken
    ) {}

    public record OrderItemResponse(
            Long productId,
            String productTitle,
            BigDecimal unitPrice,
            int quantity,
            BigDecimal lineTotal
    ) {}

    public record OrderResponse(
            Long id,
            String orderNumber,
            Long shopperId,
            String shopperName,
            Long sellerId,
            String sellerStoreName,
            OrderStatus status,
            BigDecimal totalAmount,
            String paymentReference,
            String shippingAddress,
            Instant placedAt,
            Instant shippedAt,
            List<OrderItemResponse> items
    ) {}
}
