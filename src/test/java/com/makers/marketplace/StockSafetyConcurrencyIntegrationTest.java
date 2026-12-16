package com.makers.marketplace;

import com.makers.marketplace.domain.Product;
import com.makers.marketplace.domain.ProductStatus;
import com.makers.marketplace.domain.Role;
import com.makers.marketplace.dto.AuthDtos.AuthResponse;
import com.makers.marketplace.dto.AuthDtos.RegisterRequest;
import com.makers.marketplace.dto.CartDtos.AddCartItemRequest;
import com.makers.marketplace.dto.CartDtos.CartResponse;
import com.makers.marketplace.dto.OrderDtos.CheckoutRequest;
import com.makers.marketplace.dto.ProductDtos.ProductCreateRequest;
import com.makers.marketplace.dto.ProductDtos.ProductResponse;
import com.makers.marketplace.dto.ProductDtos.ProductStatusRequest;
import com.makers.marketplace.repository.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.test.context.ActiveProfiles;
import tools.jackson.databind.ObjectMapper;

import java.math.BigDecimal;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.List;
import java.util.concurrent.*;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("test")
class StockSafetyConcurrencyIntegrationTest {

    @LocalServerPort
    private int port;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private NotificationRepository notificationRepository;

    @Autowired
    private OrderRepository orderRepository;

    @Autowired
    private CartItemRepository cartItemRepository;

    @Autowired
    private CartRepository cartRepository;

    @Autowired
    private ProductRepository productRepository;

    @Autowired
    private UserRepository userRepository;

    private final HttpClient httpClient = HttpClient.newHttpClient();

    @BeforeEach
    void cleanDatabase() {
        notificationRepository.deleteAll();
        orderRepository.deleteAll();
        cartItemRepository.deleteAll();
        cartRepository.deleteAll();
        productRepository.deleteAll();
        userRepository.deleteAll();
    }

    @Test
    void concurrentCheckoutForLastUnit_allowsExactlyOneOrderAndStockReachesZero() throws Exception {
        AuthResponse seller = register("kiln@concurrent.test", "Elena", "Kiln Studio", Role.SELLER);
        AuthResponse shopper1 = register("s1@concurrent.test", "Buyer One", null, Role.SHOPPER);
        AuthResponse shopper2 = register("s2@concurrent.test", "Buyer Two", null, Role.SHOPPER);

        // Product has exactly 1 unit in stock
        ProductResponse lastUnitProduct = createProduct(seller, new ProductCreateRequest(
                "One-of-a-Kind Teapot",
                "Last stoneware teapot in batch.",
                "ceramics",
                new BigDecimal("85.00"),
                1,
                null,
                ProductStatus.PUBLISHED));

        // Both shoppers add the last unit to their own carts
        addToCart(shopper1, lastUnitProduct.id(), 1);
        addToCart(shopper2, lastUnitProduct.id(), 1);

        ExecutorService pool = Executors.newFixedThreadPool(2);
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);

        Callable<HttpResponse<String>> checkout1 = () -> {
            ready.countDown();
            start.await(5, TimeUnit.SECONDS);
            return postJson("/api/orders/checkout", shopper1.token(),
                    new CheckoutRequest(null, "111 First Ave", "sim_1"));
        };
        Callable<HttpResponse<String>> checkout2 = () -> {
            ready.countDown();
            start.await(5, TimeUnit.SECONDS);
            return postJson("/api/orders/checkout", shopper2.token(),
                    new CheckoutRequest(null, "222 Second Ave", "sim_2"));
        };

        Future<HttpResponse<String>> future1 = pool.submit(checkout1);
        Future<HttpResponse<String>> future2 = pool.submit(checkout2);
        assertThat(ready.await(5, TimeUnit.SECONDS)).isTrue();
        start.countDown();

        HttpResponse<String> r1 = future1.get(15, TimeUnit.SECONDS);
        HttpResponse<String> r2 = future2.get(15, TimeUnit.SECONDS);
        pool.shutdown();

        List<Integer> statuses = List.of(r1.statusCode(), r2.statusCode());
        assertThat(statuses).containsExactlyInAnyOrder(201, 409);

        // Exactly one order placed and stock is 0 (never negative)
        assertThat(orderRepository.count()).isEqualTo(1);
        Product updated = productRepository.findById(lastUnitProduct.id()).orElseThrow();
        assertThat(updated.getStockQuantity()).isZero();

        // Losing shopper's cart still contains the item; winning shopper's cart is empty
        String loserToken = r1.statusCode() == 409 ? shopper1.token() : shopper2.token();
        String winnerToken = r1.statusCode() == 201 ? shopper1.token() : shopper2.token();
        assertThat(getCart(loserToken).items()).hasSize(1);
        assertThat(getCart(winnerToken).items()).isEmpty();
    }

    @Test
    void multiItemCheckoutWithOneUnavailableLine_rollsBackAllStockAndPreservesCart() throws Exception {
        AuthResponse seller = register("maker@rollback.test", "Marco", "Craft Studio", Role.SELLER);
        AuthResponse shopper = register("buyer@rollback.test", "Liam", null, Role.SHOPPER);

        ProductResponse availableItem = createProduct(seller, new ProductCreateRequest(
                "Ceramic Pitcher", "Available item", "ceramics",
                new BigDecimal("42.00"), 5, null, ProductStatus.PUBLISHED));

        ProductResponse scarceItem = createProduct(seller, new ProductCreateRequest(
                "Limited Vase", "Only 1 in stock", "ceramics",
                new BigDecimal("60.00"), 1, null, ProductStatus.PUBLISHED));

        // Shopper requests 2 of availableItem (ok) and 2 of scarceItem (exceeds stock=1)
        addToCart(shopper, availableItem.id(), 2);
        addToCart(shopper, scarceItem.id(), 2);

        HttpResponse<String> failedCheckout = postJson("/api/orders/checkout", shopper.token(),
                new CheckoutRequest(null, "500 Oak St", "sim_ok"));
        assertThat(failedCheckout.statusCode()).isEqualTo(409);

        // Verify NO stock changed for either product and cart still has both lines
        assertThat(productRepository.findById(availableItem.id()).orElseThrow().getStockQuantity()).isEqualTo(5);
        assertThat(productRepository.findById(scarceItem.id()).orElseThrow().getStockQuantity()).isEqualTo(1);
        assertThat(orderRepository.count()).isZero();
        assertThat(getCart(shopper.token()).items()).hasSize(2);
    }

    @Test
    void multiItemCheckoutWithArchivedLine_rollsBackAllStockAndPreservesCart() throws Exception {
        AuthResponse seller = register("maker@archived.test", "Marco", "Archive Studio", Role.SELLER);
        AuthResponse shopper = register("buyer@archived.test", "Liam", null, Role.SHOPPER);

        ProductResponse activeItem = createProduct(seller, new ProductCreateRequest(
                "Active Bowl", "Available item", "ceramics",
                new BigDecimal("30.00"), 4, null, ProductStatus.PUBLISHED));
        ProductResponse archivedLater = createProduct(seller, new ProductCreateRequest(
                "Discontinued Plate", "Will be archived", "ceramics",
                new BigDecimal("25.00"), 3, null, ProductStatus.PUBLISHED));

        addToCart(shopper, activeItem.id(), 1);
        addToCart(shopper, archivedLater.id(), 1);

        // Seller archives the second product before shopper checks out
        HttpResponse<String> archiveRes = patchJson(
                "/api/seller/products/" + archivedLater.id() + "/status",
                seller.token(),
                new ProductStatusRequest(ProductStatus.ARCHIVED));
        assertThat(archiveRes.statusCode()).isEqualTo(200);

        HttpResponse<String> failedCheckout = postJson("/api/orders/checkout", shopper.token(),
                new CheckoutRequest(null, "500 Oak St", "sim_ok"));
        assertThat(failedCheckout.statusCode()).isEqualTo(409);

        assertThat(productRepository.findById(activeItem.id()).orElseThrow().getStockQuantity()).isEqualTo(4);
        assertThat(productRepository.findById(archivedLater.id()).orElseThrow().getStockQuantity()).isEqualTo(3);
        assertThat(orderRepository.count()).isZero();
        assertThat(getCart(shopper.token()).items()).hasSize(2);
    }

    private AuthResponse register(String email, String name, String storeName, Role role) throws Exception {
        HttpResponse<String> res = postJson("/api/auth/register", null,
                new RegisterRequest(email, "Pass1234!", name, storeName, role));
        assertThat(res.statusCode()).isEqualTo(201);
        return objectMapper.readValue(res.body(), AuthResponse.class);
    }

    private ProductResponse createProduct(AuthResponse seller, ProductCreateRequest req) throws Exception {
        HttpResponse<String> res = postJson("/api/seller/products", seller.token(), req);
        assertThat(res.statusCode()).isEqualTo(201);
        return objectMapper.readValue(res.body(), ProductResponse.class);
    }

    private void addToCart(AuthResponse shopper, Long productId, int quantity) throws Exception {
        HttpResponse<String> res = postJson("/api/cart/items", shopper.token(),
                new AddCartItemRequest(productId, quantity));
        assertThat(res.statusCode()).isEqualTo(201);
    }

    private CartResponse getCart(String token) throws Exception {
        HttpRequest req = HttpRequest.newBuilder()
                .uri(URI.create("http://localhost:" + port + "/api/cart"))
                .header("Authorization", "Bearer " + token)
                .GET()
                .build();
        HttpResponse<String> res = httpClient.send(req, HttpResponse.BodyHandlers.ofString());
        assertThat(res.statusCode()).isEqualTo(200);
        return objectMapper.readValue(res.body(), CartResponse.class);
    }

    private HttpResponse<String> postJson(String path, String token, Object body) throws Exception {
        HttpRequest.Builder builder = HttpRequest.newBuilder()
                .uri(URI.create("http://localhost:" + port + path))
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(objectMapper.writeValueAsString(body)));
        if (token != null) {
            builder.header("Authorization", "Bearer " + token);
        }
        return httpClient.send(builder.build(), HttpResponse.BodyHandlers.ofString());
    }

    private HttpResponse<String> patchJson(String path, String token, Object body) throws Exception {
        HttpRequest req = HttpRequest.newBuilder()
                .uri(URI.create("http://localhost:" + port + path))
                .header("Content-Type", "application/json")
                .header("Authorization", "Bearer " + token)
                .method("PATCH", HttpRequest.BodyPublishers.ofString(objectMapper.writeValueAsString(body)))
                .build();
        return httpClient.send(req, HttpResponse.BodyHandlers.ofString());
    }
}
