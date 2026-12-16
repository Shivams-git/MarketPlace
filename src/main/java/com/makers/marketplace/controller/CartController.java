package com.makers.marketplace.controller;

import com.makers.marketplace.dto.CartDtos.*;
import com.makers.marketplace.security.AuthenticatedUser;
import com.makers.marketplace.service.CartService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/cart")
@SecurityRequirement(name = "bearerAuth")
@Tag(name = "Shopper Cart", description = "Manage the authenticated shopper's cart")
public class CartController {

    private final CartService cartService;

    public CartController(CartService cartService) {
        this.cartService = cartService;
    }

    @GetMapping
    @Operation(summary = "Get the authenticated shopper's cart")
    public ResponseEntity<CartResponse> getCart(@AuthenticationPrincipal AuthenticatedUser shopper) {
        return ResponseEntity.ok(cartService.getCart(shopper.getId()));
    }

    @PostMapping("/items")
    @Operation(summary = "Add a published product to cart (does not reserve stock)")
    public ResponseEntity<CartResponse> addItem(
            @AuthenticationPrincipal AuthenticatedUser shopper,
            @Valid @RequestBody AddCartItemRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(cartService.addItem(shopper.getId(), request));
    }

    @PutMapping("/items/{itemId}")
    @Operation(summary = "Update the quantity of a cart item")
    public ResponseEntity<CartResponse> updateItem(
            @AuthenticationPrincipal AuthenticatedUser shopper,
            @PathVariable Long itemId,
            @Valid @RequestBody UpdateCartItemRequest request) {
        return ResponseEntity.ok(cartService.updateItemQuantity(shopper.getId(), itemId, request));
    }

    @DeleteMapping("/items/{itemId}")
    @Operation(summary = "Remove a single item from cart")
    public ResponseEntity<CartResponse> removeItem(
            @AuthenticationPrincipal AuthenticatedUser shopper,
            @PathVariable Long itemId) {
        return ResponseEntity.ok(cartService.removeItem(shopper.getId(), itemId));
    }

    @DeleteMapping
    @Operation(summary = "Clear all items from cart")
    public ResponseEntity<Void> clearCart(@AuthenticationPrincipal AuthenticatedUser shopper) {
        cartService.clearCart(shopper.getId());
        return ResponseEntity.noContent().build();
    }
}
