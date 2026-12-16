package com.makers.marketplace;

import com.makers.marketplace.domain.ProductStatus;
import com.makers.marketplace.domain.Role;
import com.makers.marketplace.dto.AuthDtos.AuthResponse;
import com.makers.marketplace.dto.CartDtos.AddCartItemRequest;
import com.makers.marketplace.dto.CartDtos.CartResponse;
import com.makers.marketplace.dto.CartDtos.UpdateCartItemRequest;
import com.makers.marketplace.dto.OrderDtos.CheckoutRequest;
import com.makers.marketplace.dto.OrderDtos.OrderResponse;
import com.makers.marketplace.dto.ProductDtos.ProductCreateRequest;
import com.makers.marketplace.dto.ProductDtos.ProductResponse;
import com.makers.marketplace.dto.ProductDtos.ProductStatusRequest;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MvcResult;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class SecurityAndValidationIntegrationTest extends IntegrationTestSupport {

    @Test
    void enforcesRolePermissionsAndResourceOwnership() throws Exception {
        AuthResponse sellerA = registerUser("sellera@test.com", "Seller A", "Studio A", Role.SELLER);
        AuthResponse sellerB = registerUser("sellerb@test.com", "Seller B", "Studio B", Role.SELLER);
        AuthResponse shopperA = registerUser("shoppera@test.com", "Shopper A", null, Role.SHOPPER);
        AuthResponse shopperB = registerUser("shopperb@test.com", "Shopper B", null, Role.SHOPPER);

        // Unauthenticated requests get 401 JSON ApiError
        mockMvc.perform(get("/api/cart"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHORIZED"));

        // Shopper cannot call seller endpoints (403)
        ProductCreateRequest productReq = new ProductCreateRequest(
                "Ceramic Bowl", "Handcrafted", "ceramics",
                new BigDecimal("28.00"), 5, null, ProductStatus.PUBLISHED);
        mockMvc.perform(post("/api/seller/products")
                        .header("Authorization", bearer(shopperA))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(productReq)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));

        // Seller A creates product; Seller B cannot view/modify/archive it (403)
        ProductResponse prodA = createProduct(sellerA, productReq);
        mockMvc.perform(get("/api/seller/products/{id}", prodA.id())
                        .header("Authorization", bearer(sellerB)))
                .andExpect(status().isForbidden());

        mockMvc.perform(patch("/api/seller/products/{id}/status", prodA.id())
                        .header("Authorization", bearer(sellerB))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new ProductStatusRequest(ProductStatus.ARCHIVED))))
                .andExpect(status().isForbidden());

        // Seller cannot use shopper cart endpoints (403)
        mockMvc.perform(post("/api/cart/items")
                        .header("Authorization", bearer(sellerB))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new AddCartItemRequest(prodA.id(), 1))))
                .andExpect(status().isForbidden());

        // Shopper A adds product; Shopper B cannot modify Shopper A's cart item (403)
        MvcResult cartRes = mockMvc.perform(post("/api/cart/items")
                        .header("Authorization", bearer(shopperA))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new AddCartItemRequest(prodA.id(), 1))))
                .andExpect(status().isCreated())
                .andReturn();
        CartResponse cartA = objectMapper.readValue(cartRes.getResponse().getContentAsString(), CartResponse.class);
        Long itemId = cartA.items().get(0).itemId();

        mockMvc.perform(put("/api/cart/items/{itemId}", itemId)
                        .header("Authorization", bearer(shopperB))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new UpdateCartItemRequest(3))))
                .andExpect(status().isForbidden());

        // Shopper A checks out; Shopper B cannot view order and Seller B cannot ship it (403)
        MvcResult orderRes = mockMvc.perform(post("/api/orders/checkout")
                        .header("Authorization", bearer(shopperA))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new CheckoutRequest(null, "10 Main St", "sim_ok"))))
                .andExpect(status().isCreated())
                .andReturn();
        OrderResponse order = objectMapper.readValue(orderRes.getResponse().getContentAsString(), OrderResponse.class);

        mockMvc.perform(get("/api/orders/{id}", order.id())
                        .header("Authorization", bearer(shopperB)))
                .andExpect(status().isForbidden());

        mockMvc.perform(post("/api/seller/orders/{id}/ship", order.id())
                        .header("Authorization", bearer(sellerB)))
                .andExpect(status().isForbidden());
    }

    @Test
    void enforcesValidationStateTransitionsAndSingleSellerPerCheckout() throws Exception {
        AuthResponse sellerA = registerUser("s1@test.com", "S1", "Store One", Role.SELLER);
        AuthResponse sellerB = registerUser("s2@test.com", "S2", "Store Two", Role.SELLER);
        AuthResponse shopper = registerUser("sh1@test.com", "Sh1", null, Role.SHOPPER);

        // Negative stock and zero price rejected with 400 validation error
        ProductCreateRequest invalidProd = new ProductCreateRequest(
                "Bad Item", "Desc", "ceramics", BigDecimal.ZERO, -2, null, ProductStatus.PUBLISHED);
        mockMvc.perform(post("/api/seller/products")
                        .header("Authorization", bearer(sellerA))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(invalidProd)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.fieldErrors.length()").value(2));

        ProductResponse pA = createProduct(sellerA, new ProductCreateRequest(
                "Clay Cup", "Cup", "ceramics", new BigDecimal("20.00"), 4, null, ProductStatus.PUBLISHED));
        ProductResponse pB = createProduct(sellerB, new ProductCreateRequest(
                "Wood Spoon", "Spoon", "woodwork", new BigDecimal("15.00"), 4, null, ProductStatus.PUBLISHED));

        // Non-positive cart quantity rejected
        mockMvc.perform(post("/api/cart/items")
                        .header("Authorization", bearer(shopper))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new AddCartItemRequest(pA.id(), 0))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));

        // Add items from two different sellers
        mockMvc.perform(post("/api/cart/items")
                        .header("Authorization", bearer(shopper))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new AddCartItemRequest(pA.id(), 1))))
                .andExpect(status().isCreated());
        mockMvc.perform(post("/api/cart/items")
                        .header("Authorization", bearer(shopper))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new AddCartItemRequest(pB.id(), 2))))
                .andExpect(status().isCreated());

        // Checkout without sellerId fails because cart has multiple sellers
        mockMvc.perform(post("/api/orders/checkout")
                        .header("Authorization", bearer(shopper))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new CheckoutRequest(null, "10 Main St", "sim_ok"))))
                .andExpect(status().isBadRequest());

        // Checkout specifying sellerA clears only sellerA's item and leaves sellerB's item in cart
        mockMvc.perform(post("/api/orders/checkout")
                        .header("Authorization", bearer(shopper))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new CheckoutRequest(sellerA.user().id(), "10 Main St", "sim_ok"))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.totalAmount").value(20.00));

        MvcResult remainingCartRes = mockMvc.perform(get("/api/cart")
                        .header("Authorization", bearer(shopper)))
                .andExpect(status().isOk())
                .andReturn();
        CartResponse remainingCart = objectMapper.readValue(
                remainingCartRes.getResponse().getContentAsString(), CartResponse.class);
        assertThat(remainingCart.items()).hasSize(1);
        assertThat(remainingCart.items().get(0).productId()).isEqualTo(pB.id());

        // Archived product cannot transition back to PUBLISHED (409 Conflict)
        mockMvc.perform(patch("/api/seller/products/{id}/status", pA.id())
                        .header("Authorization", bearer(sellerA))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new ProductStatusRequest(ProductStatus.ARCHIVED))))
                .andExpect(status().isOk());

        mockMvc.perform(patch("/api/seller/products/{id}/status", pA.id())
                        .header("Authorization", bearer(sellerA))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new ProductStatusRequest(ProductStatus.PUBLISHED))))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("INVALID_STATUS_TRANSITION"));
    }

    private ProductResponse createProduct(AuthResponse seller, ProductCreateRequest request) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/seller/products")
                        .header("Authorization", bearer(seller))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isCreated())
                .andReturn();
        return objectMapper.readValue(result.getResponse().getContentAsString(), ProductResponse.class);
    }
}
