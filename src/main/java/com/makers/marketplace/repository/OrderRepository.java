package com.makers.marketplace.repository;

import com.makers.marketplace.domain.Order;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface OrderRepository extends JpaRepository<Order, Long> {

    @Query("""
           SELECT DISTINCT o FROM Order o
           JOIN FETCH o.shopper
           JOIN FETCH o.seller
           LEFT JOIN FETCH o.items i
           LEFT JOIN FETCH i.product
           WHERE o.shopper.id = :shopperId
           ORDER BY o.placedAt DESC, o.id DESC
           """)
    List<Order> findByShopperIdWithDetails(@Param("shopperId") Long shopperId);

    @Query("""
           SELECT DISTINCT o FROM Order o
           JOIN FETCH o.shopper
           JOIN FETCH o.seller
           LEFT JOIN FETCH o.items i
           LEFT JOIN FETCH i.product
           WHERE o.seller.id = :sellerId
           ORDER BY o.placedAt DESC, o.id DESC
           """)
    List<Order> findBySellerIdWithDetails(@Param("sellerId") Long sellerId);

    @Query("""
           SELECT DISTINCT o FROM Order o
           JOIN FETCH o.shopper
           JOIN FETCH o.seller
           LEFT JOIN FETCH o.items i
           LEFT JOIN FETCH i.product
           WHERE o.id = :id
           """)
    Optional<Order> findByIdWithDetails(@Param("id") Long id);
}
