package com.makers.marketplace.controller;

import com.makers.marketplace.dto.OrderDtos.OrderResponse;
import com.makers.marketplace.security.AuthenticatedUser;
import com.makers.marketplace.service.OrderService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/seller/orders")
@SecurityRequirement(name = "bearerAuth")
@Tag(name = "Seller Fulfilment", description = "View incoming orders and mark orders shipped")
public class SellerOrderController {

    private final OrderService orderService;

    public SellerOrderController(OrderService orderService) {
        this.orderService = orderService;
    }

    @GetMapping
    @Operation(summary = "List orders placed with the authenticated seller")
    public ResponseEntity<List<OrderResponse>> sellerOrders(@AuthenticationPrincipal AuthenticatedUser seller) {
        return ResponseEntity.ok(orderService.getSellerOrders(seller.getId()));
    }

    @GetMapping("/{id}")
    @Operation(summary = "Get details for a seller's order")
    public ResponseEntity<OrderResponse> getSellerOrder(
            @AuthenticationPrincipal AuthenticatedUser seller,
            @PathVariable Long id) {
        return ResponseEntity.ok(orderService.getSellerOrder(seller.getId(), id));
    }

    @PostMapping("/{id}/ship")
    @Operation(summary = "Mark a PLACED order as SHIPPED and notify the shopper")
    public ResponseEntity<OrderResponse> shipOrder(
            @AuthenticationPrincipal AuthenticatedUser seller,
            @PathVariable Long id) {
        return ResponseEntity.ok(orderService.shipOrder(seller.getId(), id));
    }
}
