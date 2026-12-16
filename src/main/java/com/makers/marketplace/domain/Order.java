package com.makers.marketplace.domain;

import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

@Entity
@Table(name = "marketplace_orders", indexes = {
        @Index(name = "idx_orders_shopper", columnList = "shopper_id"),
        @Index(name = "idx_orders_seller", columnList = "seller_id")
}, uniqueConstraints = {
        @UniqueConstraint(name = "uk_orders_number", columnNames = "orderNumber")
})
public class Order {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 40)
    private String orderNumber;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "shopper_id", nullable = false)
    private User shopper;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "seller_id", nullable = false)
    private User seller;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private OrderStatus status = OrderStatus.PLACED;

    @Column(nullable = false, precision = 12, scale = 2)
    private BigDecimal totalAmount;

    @Column(nullable = false, length = 80)
    private String paymentReference;

    @Column(nullable = false, length = 500)
    private String shippingAddress;

    @Column(nullable = false, updatable = false)
    private Instant placedAt;

    private Instant shippedAt;

    @OneToMany(mappedBy = "order", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("id ASC")
    private List<OrderItem> items = new ArrayList<>();

    protected Order() {
    }

    public Order(String orderNumber, User shopper, User seller, BigDecimal totalAmount,
                 String paymentReference, String shippingAddress) {
        this.orderNumber = orderNumber;
        this.shopper = shopper;
        this.seller = seller;
        this.status = OrderStatus.PLACED;
        this.totalAmount = totalAmount;
        this.paymentReference = paymentReference;
        this.shippingAddress = shippingAddress.trim();
    }

    @PrePersist
    void onCreate() {
        this.placedAt = Instant.now();
    }

    public void addItem(OrderItem item) {
        items.add(item);
        item.setOrder(this);
    }

    public void markShipped() {
        this.status = OrderStatus.SHIPPED;
        this.shippedAt = Instant.now();
    }

    public Long getId() { return id; }
    public String getOrderNumber() { return orderNumber; }
    public User getShopper() { return shopper; }
    public User getSeller() { return seller; }
    public OrderStatus getStatus() { return status; }
    public BigDecimal getTotalAmount() { return totalAmount; }
    public String getPaymentReference() { return paymentReference; }
    public String getShippingAddress() { return shippingAddress; }
    public Instant getPlacedAt() { return placedAt; }
    public Instant getShippedAt() { return shippedAt; }
    public List<OrderItem> getItems() { return items; }
}
