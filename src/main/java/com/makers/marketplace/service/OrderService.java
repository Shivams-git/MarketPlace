package com.makers.marketplace.service;

import com.makers.marketplace.domain.*;
import com.makers.marketplace.dto.OrderDtos.*;
import com.makers.marketplace.exception.BadRequestException;
import com.makers.marketplace.exception.ConflictException;
import com.makers.marketplace.exception.ForbiddenOperationException;
import com.makers.marketplace.exception.ResourceNotFoundException;
import com.makers.marketplace.repository.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.*;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
public class OrderService {

    private final OrderRepository orderRepository;
    private final CartRepository cartRepository;
    private final CartItemRepository cartItemRepository;
    private final ProductRepository productRepository;
    private final UserRepository userRepository;
    private final NotificationRepository notificationRepository;

    public OrderService(OrderRepository orderRepository,
                        CartRepository cartRepository,
                        CartItemRepository cartItemRepository,
                        ProductRepository productRepository,
                        UserRepository userRepository,
                        NotificationRepository notificationRepository) {
        this.orderRepository = orderRepository;
        this.cartRepository = cartRepository;
        this.cartItemRepository = cartItemRepository;
        this.productRepository = productRepository;
        this.userRepository = userRepository;
        this.notificationRepository = notificationRepository;
    }

    /**
     * Stock-safe atomic checkout for a single seller's lines in the shopper's cart.
     * Acquires pessimistic write locks in deterministic product ID order before reading
     * and validating stock, then commits order, stock decrements, and cart cleanup together.
     */
    @Transactional
    public OrderResponse checkout(Long shopperId, CheckoutRequest request) {
        List<CartItemRepository.CheckoutLineProjection> allLines =
                cartItemRepository.findCheckoutLinesByShopperId(shopperId);

        if (allLines.isEmpty()) {
            throw new BadRequestException("Cannot checkout with an empty cart");
        }

        Set<Long> distinctSellers = allLines.stream()
                .map(CartItemRepository.CheckoutLineProjection::getSellerId)
                .collect(Collectors.toCollection(LinkedHashSet::new));

        Long targetSellerId;
        if (request.sellerId() != null) {
            targetSellerId = request.sellerId();
        } else if (distinctSellers.size() == 1) {
            targetSellerId = distinctSellers.iterator().next();
        } else {
            throw new BadRequestException(
                    "Cart contains items from multiple sellers; specify sellerId for one-seller-per-checkout");
        }

        List<CartItemRepository.CheckoutLineProjection> targetLines = allLines.stream()
                .filter(line -> line.getSellerId().equals(targetSellerId))
                .toList();

        if (targetLines.isEmpty()) {
            throw new BadRequestException("No cart items found for seller " + targetSellerId);
        }

        if (request.paymentToken() != null &&
                ("DECLINED".equalsIgnoreCase(request.paymentToken().trim())
                        || "FAIL".equalsIgnoreCase(request.paymentToken().trim()))) {
            throw new BadRequestException("Simulated payment was declined");
        }

        // Lock products in ascending ID order before any entity load so fresh committed stock is read
        List<Long> productIds = targetLines.stream()
                .map(CartItemRepository.CheckoutLineProjection::getProductId)
                .sorted()
                .toList();

        Map<Long, Product> lockedProducts = productRepository.findAllByIdInOrderByIdAscForUpdate(productIds)
                .stream()
                .collect(Collectors.toMap(Product::getId, Function.identity()));

        // Validate ALL lines before mutating stock or cart
        for (CartItemRepository.CheckoutLineProjection line : targetLines) {
            Product product = lockedProducts.get(line.getProductId());
            if (product == null) {
                throw new ConflictException("PRODUCT_UNAVAILABLE",
                        "Product " + line.getProductId() + " no longer exists");
            }
            if (product.getStatus() != ProductStatus.PUBLISHED) {
                throw new ConflictException("PRODUCT_UNAVAILABLE",
                        "Product '" + product.getTitle() + "' is not available (status: " + product.getStatus() + ")");
            }
            if (product.getStockQuantity() < line.getQuantity()) {
                throw new ConflictException("INSUFFICIENT_STOCK",
                        "Insufficient stock for '" + product.getTitle() + "': requested "
                                + line.getQuantity() + ", available " + product.getStockQuantity());
            }
        }

        User shopper = userRepository.findById(shopperId)
                .orElseThrow(() -> new ResourceNotFoundException("Shopper not found"));
        User seller = lockedProducts.get(targetLines.get(0).getProductId()).getSeller();

        BigDecimal totalAmount = BigDecimal.ZERO;
        List<OrderItem> orderItems = new ArrayList<>();

        for (CartItemRepository.CheckoutLineProjection line : targetLines) {
            Product product = lockedProducts.get(line.getProductId());
            product.setStockQuantity(product.getStockQuantity() - line.getQuantity());

            BigDecimal serverPrice = product.getPrice();
            OrderItem orderItem = new OrderItem(
                    product,
                    product.getTitle(),
                    serverPrice,
                    line.getQuantity()
            );
            orderItems.add(orderItem);
            totalAmount = totalAmount.add(orderItem.getLineTotal());
        }

        String orderNumber = "ORD-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase();
        String paymentRef = "PAY-" + UUID.randomUUID().toString().substring(0, 10).toUpperCase();

        Order order = new Order(orderNumber, shopper, seller, totalAmount, paymentRef, request.shippingAddress());
        orderItems.forEach(order::addItem);

        Order savedOrder = orderRepository.save(order);

        // Remove only the purchased cart lines
        Set<Long> purchasedCartItemIds = targetLines.stream()
                .map(CartItemRepository.CheckoutLineProjection::getCartItemId)
                .collect(Collectors.toSet());

        Cart cart = cartRepository.findByShopperIdWithItems(shopperId)
                .orElseThrow(() -> new IllegalStateException("Cart not found during checkout"));
        cart.getItems().removeIf(ci -> purchasedCartItemIds.contains(ci.getId()));
        cart.touch();
        cartRepository.save(cart);

        return toResponse(savedOrder);
    }

    @Transactional(readOnly = true)
    public List<OrderResponse> getShopperOrders(Long shopperId) {
        return orderRepository.findByShopperIdWithDetails(shopperId).stream()
                .map(OrderService::toResponse)
                .toList();
    }

    @Transactional(readOnly = true)
    public OrderResponse getShopperOrder(Long shopperId, Long orderId) {
        Order order = orderRepository.findByIdWithDetails(orderId)
                .orElseThrow(() -> new ResourceNotFoundException("Order not found: " + orderId));
        if (!order.getShopper().getId().equals(shopperId)) {
            throw new ForbiddenOperationException("You do not have access to order " + orderId);
        }
        return toResponse(order);
    }

    @Transactional(readOnly = true)
    public List<OrderResponse> getSellerOrders(Long sellerId) {
        return orderRepository.findBySellerIdWithDetails(sellerId).stream()
                .map(OrderService::toResponse)
                .toList();
    }

    @Transactional(readOnly = true)
    public OrderResponse getSellerOrder(Long sellerId, Long orderId) {
        Order order = orderRepository.findByIdWithDetails(orderId)
                .orElseThrow(() -> new ResourceNotFoundException("Order not found: " + orderId));
        if (!order.getSeller().getId().equals(sellerId)) {
            throw new ForbiddenOperationException("You do not own order " + orderId);
        }
        return toResponse(order);
    }

    @Transactional
    public OrderResponse shipOrder(Long sellerId, Long orderId) {
        Order order = orderRepository.findByIdWithDetails(orderId)
                .orElseThrow(() -> new ResourceNotFoundException("Order not found: " + orderId));
        if (!order.getSeller().getId().equals(sellerId)) {
            throw new ForbiddenOperationException("You do not own order " + orderId);
        }
        if (order.getStatus() != OrderStatus.PLACED) {
            throw new ConflictException("INVALID_ORDER_STATUS",
                    "Order " + order.getOrderNumber() + " cannot be marked shipped from status " + order.getStatus());
        }

        order.markShipped();
        Order saved = orderRepository.save(order);

        String storeLabel = order.getSeller().getStoreName() != null
                ? order.getSeller().getStoreName()
                : order.getSeller().getFullName();

        Notification notification = new Notification(
                order.getShopper(),
                order.getId(),
                NotificationType.ORDER_SHIPPED,
                "Your order " + order.getOrderNumber() + " from " + storeLabel + " has been shipped."
        );
        notificationRepository.save(notification);

        return toResponse(saved);
    }

    public static OrderResponse toResponse(Order order) {
        List<OrderItemResponse> itemResponses = order.getItems().stream()
                .map(item -> new OrderItemResponse(
                        item.getProduct().getId(),
                        item.getProductTitleSnapshot(),
                        item.getUnitPrice(),
                        item.getQuantity(),
                        item.getLineTotal()
                ))
                .toList();

        return new OrderResponse(
                order.getId(),
                order.getOrderNumber(),
                order.getShopper().getId(),
                order.getShopper().getFullName(),
                order.getSeller().getId(),
                order.getSeller().getStoreName(),
                order.getStatus(),
                order.getTotalAmount(),
                order.getPaymentReference(),
                order.getShippingAddress(),
                order.getPlacedAt(),
                order.getShippedAt(),
                itemResponses
        );
    }
}
