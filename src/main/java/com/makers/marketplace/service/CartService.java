package com.makers.marketplace.service;

import com.makers.marketplace.domain.Cart;
import com.makers.marketplace.domain.CartItem;
import com.makers.marketplace.domain.Product;
import com.makers.marketplace.domain.ProductStatus;
import com.makers.marketplace.domain.User;
import com.makers.marketplace.dto.CartDtos.*;
import com.makers.marketplace.exception.BadRequestException;
import com.makers.marketplace.exception.ConflictException;
import com.makers.marketplace.exception.ForbiddenOperationException;
import com.makers.marketplace.exception.ResourceNotFoundException;
import com.makers.marketplace.repository.CartItemRepository;
import com.makers.marketplace.repository.CartRepository;
import com.makers.marketplace.repository.ProductRepository;
import com.makers.marketplace.repository.UserRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.List;

@Service
public class CartService {

    private final CartRepository cartRepository;
    private final CartItemRepository cartItemRepository;
    private final ProductRepository productRepository;
    private final UserRepository userRepository;

    public CartService(CartRepository cartRepository,
                       CartItemRepository cartItemRepository,
                       ProductRepository productRepository,
                       UserRepository userRepository) {
        this.cartRepository = cartRepository;
        this.cartItemRepository = cartItemRepository;
        this.productRepository = productRepository;
        this.userRepository = userRepository;
    }

    @Transactional(readOnly = true)
    public CartResponse getCart(Long shopperId) {
        return cartRepository.findByShopperIdWithItems(shopperId)
                .map(CartService::toResponse)
                .orElseGet(() -> new CartResponse(null, List.of(), BigDecimal.ZERO, List.of()));
    }

    @Transactional
    public CartResponse addItem(Long shopperId, AddCartItemRequest request) {
        Product product = productRepository.findByIdWithSeller(request.productId())
                .orElseThrow(() -> new ResourceNotFoundException("Product not found: " + request.productId()));

        if (product.getStatus() != ProductStatus.PUBLISHED) {
            throw new ConflictException("PRODUCT_NOT_PUBLISHED",
                    "Only published products can be added to a cart");
        }
        if (product.getSeller().getId().equals(shopperId)) {
            throw new BadRequestException("You cannot add your own product to your cart");
        }

        Cart cart = getOrCreateCart(shopperId);
        CartItem existing = cartItemRepository.findByCartIdAndProductId(cart.getId(), product.getId())
                .orElse(null);

        if (existing != null) {
            existing.setQuantity(existing.getQuantity() + request.quantity());
        } else {
            CartItem item = new CartItem(cart, product, request.quantity());
            cart.getItems().add(item);
        }
        cart.touch();
        cartRepository.save(cart);

        Cart refreshed = cartRepository.findByShopperIdWithItems(shopperId)
                .orElseThrow(() -> new IllegalStateException("Cart missing after save"));
        return toResponse(refreshed);
    }

    @Transactional
    public CartResponse updateItemQuantity(Long shopperId, Long itemId, UpdateCartItemRequest request) {
        CartItem item = cartItemRepository.findByIdWithCart(itemId)
                .orElseThrow(() -> new ResourceNotFoundException("Cart item not found: " + itemId));

        if (!item.getCart().getShopper().getId().equals(shopperId)) {
            throw new ForbiddenOperationException("You do not own cart item " + itemId);
        }

        item.setQuantity(request.quantity());
        item.getCart().touch();
        cartItemRepository.save(item);

        Cart refreshed = cartRepository.findByShopperIdWithItems(shopperId)
                .orElseThrow(() -> new IllegalStateException("Cart missing after update"));
        return toResponse(refreshed);
    }

    @Transactional
    public CartResponse removeItem(Long shopperId, Long itemId) {
        CartItem item = cartItemRepository.findByIdWithCart(itemId)
                .orElseThrow(() -> new ResourceNotFoundException("Cart item not found: " + itemId));

        if (!item.getCart().getShopper().getId().equals(shopperId)) {
            throw new ForbiddenOperationException("You do not own cart item " + itemId);
        }

        Cart cart = item.getCart();
        cart.getItems().remove(item);
        cart.touch();
        cartRepository.save(cart);

        Cart refreshed = cartRepository.findByShopperIdWithItems(shopperId).orElse(cart);
        return toResponse(refreshed);
    }

    @Transactional
    public void clearCart(Long shopperId) {
        cartRepository.findByShopperIdWithItems(shopperId).ifPresent(cart -> {
            cart.getItems().clear();
            cart.touch();
            cartRepository.save(cart);
        });
    }

    private Cart getOrCreateCart(Long shopperId) {
        return cartRepository.findByShopperId(shopperId).orElseGet(() -> {
            User shopper = userRepository.findById(shopperId)
                    .orElseThrow(() -> new ResourceNotFoundException("Shopper not found"));
            return cartRepository.save(new Cart(shopper));
        });
    }

    public static CartResponse toResponse(Cart cart) {
        List<CartItemResponse> items = cart.getItems().stream()
                .map(ci -> {
                    Product p = ci.getProduct();
                    BigDecimal lineTotal = p.getPrice().multiply(BigDecimal.valueOf(ci.getQuantity()));
                    return new CartItemResponse(
                            ci.getId(),
                            p.getId(),
                            p.getSeller().getId(),
                            p.getSeller().getStoreName(),
                            p.getTitle(),
                            p.getPhotoUrl(),
                            p.getPrice(),
                            ci.getQuantity(),
                            lineTotal,
                            p.getStockQuantity(),
                            p.getStatus()
                    );
                })
                .toList();

        BigDecimal total = items.stream()
                .map(CartItemResponse::lineTotal)
                .reduce(BigDecimal.ZERO, BigDecimal::add);

        List<Long> sellerIds = items.stream()
                .map(CartItemResponse::sellerId)
                .distinct()
                .toList();

        return new CartResponse(cart.getId(), items, total, sellerIds);
    }
}
