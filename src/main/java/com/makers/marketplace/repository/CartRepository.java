package com.makers.marketplace.repository;

import com.makers.marketplace.domain.Cart;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;

public interface CartRepository extends JpaRepository<Cart, Long> {

    Optional<Cart> findByShopperId(Long shopperId);

    @Query("""
           SELECT DISTINCT c FROM Cart c
           LEFT JOIN FETCH c.items i
           LEFT JOIN FETCH i.product p
           LEFT JOIN FETCH p.seller
           WHERE c.shopper.id = :shopperId
           """)
    Optional<Cart> findByShopperIdWithItems(@Param("shopperId") Long shopperId);
}
