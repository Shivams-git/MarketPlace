package com.makers.marketplace.repository;

import com.makers.marketplace.domain.CartItem;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface CartItemRepository extends JpaRepository<CartItem, Long> {

    Optional<CartItem> findByCartIdAndProductId(Long cartId, Long productId);

    @Query("""
           SELECT ci FROM CartItem ci
           JOIN FETCH ci.cart c
           WHERE ci.id = :itemId
           """)
    Optional<CartItem> findByIdWithCart(@Param("itemId") Long itemId);

    interface CheckoutLineProjection {
        Long getCartItemId();
        Long getProductId();
        Long getSellerId();
        int getQuantity();
    }

    /**
     * Reads checkout line IDs without loading Product entities into the JPA persistence context,
     * ensuring the subsequent PESSIMISTIC_WRITE query loads fresh committed stock rows.
     */
    @Query("""
           SELECT ci.id AS cartItemId,
                  ci.product.id AS productId,
                  ci.product.seller.id AS sellerId,
                  ci.quantity AS quantity
           FROM CartItem ci
           WHERE ci.cart.shopper.id = :shopperId
           ORDER BY ci.product.id ASC
           """)
    List<CheckoutLineProjection> findCheckoutLinesByShopperId(@Param("shopperId") Long shopperId);
}
