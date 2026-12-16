package com.makers.marketplace;

import com.makers.marketplace.domain.OrderStatus;
import com.makers.marketplace.domain.ProductStatus;
import com.makers.marketplace.domain.Role;
import com.makers.marketplace.dto.AuthDtos.AuthResponse;
import com.makers.marketplace.dto.CartDtos.AddCartItemRequest;
import com.makers.marketplace.dto.CartDtos.CartResponse;
import com.makers.marketplace.dto.OrderDtos.CheckoutRequest;
import com.makers.marketplace.dto.OrderDtos.OrderResponse;
import com.makers.marketplace.dto.ProductDtos.ProductCreateRequest;
import com.makers.marketplace.dto.ProductDtos.ProductResponse;
import com.makers.marketplace.dto.ProductDtos.ProductStatusRequest;
import com.makers.marketplace.dto.ProductDtos.ProductUpdateRequest;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MvcResult;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class MarketplaceFlowIntegrationTest extends IntegrationTestSupport {

    @Test
    void endToEndDemo_filterCeramics_addToCart_checkout_ship_notify_andPreserveArchivedHistory() throws Exception {
        AuthResponse seller = registerUser("potter@clay.test", "Elena Vance", "Earth & Kiln", Role.SELLER);
        AuthResponse shopper = registerUser("buyer@shop.test", "Aria Patel", null, Role.SHOPPER);

        // Seller creates a ceramic mug (PUBLISHED), a ceramic draft, and a woodwork product (PUBLISHED)
        ProductResponse mug = createProduct(seller, new ProductCreateRequest(
                "Speckled Stoneware Mug",
                "Wheel-thrown ceramic mug with oat glaze.",
                "ceramics",
                new BigDecimal("34.00"),
                5,
                null,
                ProductStatus.PUBLISHED));

        createProduct(seller, new ProductCreateRequest(
                "Unfinished Clay Prototype",
                "Still in kiln testing.",
                "ceramics",
                new BigDecimal("49.00"),
                2,
                null,
                ProductStatus.DRAFT));

        createProduct(seller, new ProductCreateRequest(
                "Walnut Board",
                "Oiled hardwood serving board.",
                "woodwork",
                new BigDecimal("65.00"),
                4,
                null,
                ProductStatus.PUBLISHED));

        // Seller uploads a product photo for the mug and verifies it can be downloaded
        MockMultipartFile photo = new MockMultipartFile(
                "file", "mug.png", "image/png", new byte[]{1, 2, 3, 4, 5});
        MvcResult uploadResult = mockMvc.perform(multipart("/api/seller/products/{id}/photo", mug.id())
                        .file(photo)
                        .header("Authorization", bearer(seller)))
                .andExpect(status().isOk())
                .andReturn();
        ProductResponse mugWithPhoto = objectMapper.readValue(
                uploadResult.getResponse().getContentAsString(), ProductResponse.class);
        assertThat(mugWithPhoto.photoUrl()).startsWith("/api/files/");

        mockMvc.perform(get(mugWithPhoto.photoUrl()))
                .andExpect(status().isOk())
                .andExpect(content().contentType("image/png"))
                .andExpect(content().bytes(new byte[]{1, 2, 3, 4, 5}));

        // Shopper filters published products for ceramics (drafts and woodwork excluded)
        mockMvc.perform(get("/api/products")
                        .param("category", "ceramics")
                        .param("minPrice", "20.00")
                        .param("maxPrice", "40.00"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content.length()").value(1))
                .andExpect(jsonPath("$.content[0].id").value(mug.id()))
                .andExpect(jsonPath("$.content[0].title").value("Speckled Stoneware Mug"));

        // Shopper adds 2 mugs to cart -> stock MUST remain 5 (cart does not reserve stock)
        MvcResult cartRes = mockMvc.perform(post("/api/cart/items")
                        .header("Authorization", bearer(shopper))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new AddCartItemRequest(mug.id(), 2))))
                .andExpect(status().isCreated())
                .andReturn();
        CartResponse cart = objectMapper.readValue(cartRes.getResponse().getContentAsString(), CartResponse.class);
        assertThat(cart.totalAmount()).isEqualByComparingTo("68.00");

        mockMvc.perform(get("/api/products/{id}", mug.id()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.stockQuantity").value(5));

        // Shopper completes simulated checkout -> stock becomes 3, cart is cleared, server-side total = 68.00
        MvcResult checkoutRes = mockMvc.perform(post("/api/orders/checkout")
                        .header("Authorization", bearer(shopper))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new CheckoutRequest(null, "123 Maker Lane, Portland", "sim_visa"))))
                .andExpect(status().isCreated())
                .andReturn();
        OrderResponse placedOrder = objectMapper.readValue(
                checkoutRes.getResponse().getContentAsString(), OrderResponse.class);
        assertThat(placedOrder.status()).isEqualTo(OrderStatus.PLACED);
        assertThat(placedOrder.totalAmount()).isEqualByComparingTo("68.00");
        assertThat(placedOrder.items()).hasSize(1);
        assertThat(placedOrder.items().get(0).unitPrice()).isEqualByComparingTo("34.00");

        mockMvc.perform(get("/api/products/{id}", mug.id()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.stockQuantity").value(3));

        mockMvc.perform(get("/api/cart").header("Authorization", bearer(shopper)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items.length()").value(0));

        // Seller changes mug price to 45.00 and then archives the listing
        mockMvc.perform(put("/api/seller/products/{id}", mug.id())
                        .header("Authorization", bearer(seller))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new ProductUpdateRequest(
                                "Speckled Stoneware Mug",
                                "Updated description",
                                "ceramics",
                                new BigDecimal("45.00"),
                                3,
                                null))))
                .andExpect(status().isOk());

        mockMvc.perform(patch("/api/seller/products/{id}/status", mug.id())
                        .header("Authorization", bearer(seller))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new ProductStatusRequest(ProductStatus.ARCHIVED))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("ARCHIVED"));

        // Archived product disappears from public catalog
        mockMvc.perform(get("/api/products").param("category", "ceramics"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content.length()").value(0));

        // Seller marks the order SHIPPED -> shopper receives in-app notification
        mockMvc.perform(post("/api/seller/orders/{id}/ship", placedOrder.id())
                        .header("Authorization", bearer(seller)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("SHIPPED"))
                .andExpect(jsonPath("$.shippedAt").isNotEmpty());

        mockMvc.perform(get("/api/notifications")
                        .param("unreadOnly", "true")
                        .header("Authorization", bearer(shopper)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].type").value("ORDER_SHIPPED"))
                .andExpect(jsonPath("$[0].orderId").value(placedOrder.id()))
                .andExpect(jsonPath("$[0].read").value(false));

        // Shopper views order history -> sees SHIPPED status and original checkout price (34.00, NOT 45.00)
        mockMvc.perform(get("/api/orders/{id}", placedOrder.id())
                        .header("Authorization", bearer(shopper)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("SHIPPED"))
                .andExpect(jsonPath("$.totalAmount").value(68.00))
                .andExpect(jsonPath("$.items[0].unitPrice").value(34.00));

        // OpenAPI spec and health endpoint are publicly accessible
        mockMvc.perform(get("/api/health"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("UP"));

        mockMvc.perform(get("/v3/api-docs"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.info.title").value("Independent Makers Marketplace API"));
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
