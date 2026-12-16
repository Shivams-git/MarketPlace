package com.makers.marketplace.controller;

import com.makers.marketplace.dto.OrderDtos.CheckoutRequest;
import com.makers.marketplace.dto.OrderDtos.OrderResponse;
import com.makers.marketplace.security.AuthenticatedUser;
import com.makers.marketplace.service.OrderService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/orders")
@SecurityRequirement(name = "bearerAuth")
@Tag(name = "Shopper Orders", description = "Stock-safe checkout and shopper order tracking")
public class ShopperOrderController {

    private final OrderService orderService;

    public ShopperOrderController(OrderService orderService) {
        this.orderService = orderService;
    }

    @PostMapping("/checkout")
    @Operation(summary = "Simulate payment and perform stock-safe checkout for one seller")
    public ResponseEntity<OrderResponse> checkout(
            @AuthenticationPrincipal AuthenticatedUser shopper,
            @Valid @RequestBody CheckoutRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(orderService.checkout(shopper.getId(), request));
    }

    @GetMapping
    @Operation(summary = "List the authenticated shopper's order history")
    public ResponseEntity<List<OrderResponse>> myOrders(@AuthenticationPrincipal AuthenticatedUser shopper) {
        return ResponseEntity.ok(orderService.getShopperOrders(shopper.getId()));
    }

    @GetMapping("/{id}")
    @Operation(summary = "Get details and checkout prices for an owned order")
    public ResponseEntity<OrderResponse> getOrder(
            @AuthenticationPrincipal AuthenticatedUser shopper,
            @PathVariable Long id) {
        return ResponseEntity.ok(orderService.getShopperOrder(shopper.getId(), id));
    }
}
