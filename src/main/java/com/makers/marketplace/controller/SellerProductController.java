package com.makers.marketplace.controller;

import com.makers.marketplace.domain.ProductStatus;
import com.makers.marketplace.dto.ProductDtos.*;
import com.makers.marketplace.security.AuthenticatedUser;
import com.makers.marketplace.service.ProductService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/api/seller/products")
@SecurityRequirement(name = "bearerAuth")
@Tag(name = "Seller Listings", description = "Seller product creation, editing, status lifecycle, and photo upload")
public class SellerProductController {

    private final ProductService productService;

    public SellerProductController(ProductService productService) {
        this.productService = productService;
    }

    @GetMapping
    @Operation(summary = "List the authenticated seller's own listings")
    public ResponseEntity<Page<ProductResponse>> myProducts(
            @AuthenticationPrincipal AuthenticatedUser seller,
            @RequestParam(required = false) ProductStatus status,
            @PageableDefault(size = 20, sort = "createdAt", direction = Sort.Direction.DESC) Pageable pageable) {
        return ResponseEntity.ok(productService.getSellerProducts(seller.getId(), status, pageable));
    }

    @GetMapping("/{id}")
    @Operation(summary = "Get a single listing owned by the authenticated seller")
    public ResponseEntity<ProductResponse> getMyProduct(
            @AuthenticationPrincipal AuthenticatedUser seller,
            @PathVariable Long id) {
        return ResponseEntity.ok(productService.getSellerProduct(seller.getId(), id));
    }

    @PostMapping
    @Operation(summary = "Create a new product listing (defaults to DRAFT)")
    public ResponseEntity<ProductResponse> createProduct(
            @AuthenticationPrincipal AuthenticatedUser seller,
            @Valid @RequestBody ProductCreateRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(productService.createProduct(seller.getId(), request));
    }

    @PutMapping("/{id}")
    @Operation(summary = "Update an existing non-archived product listing owned by the seller")
    public ResponseEntity<ProductResponse> updateProduct(
            @AuthenticationPrincipal AuthenticatedUser seller,
            @PathVariable Long id,
            @Valid @RequestBody ProductUpdateRequest request) {
        return ResponseEntity.ok(productService.updateProduct(seller.getId(), id, request));
    }

    @PatchMapping("/{id}/status")
    @Operation(summary = "Transition product status (DRAFT, PUBLISHED, ARCHIVED)")
    public ResponseEntity<ProductResponse> updateStatus(
            @AuthenticationPrincipal AuthenticatedUser seller,
            @PathVariable Long id,
            @Valid @RequestBody ProductStatusRequest request) {
        return ResponseEntity.ok(productService.updateProductStatus(seller.getId(), id, request.status()));
    }

    @PostMapping(value = "/{id}/photo", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @Operation(summary = "Upload a product photo for an owned listing")
    public ResponseEntity<ProductResponse> uploadPhoto(
            @AuthenticationPrincipal AuthenticatedUser seller,
            @PathVariable Long id,
            @RequestPart("file") MultipartFile file) {
        return ResponseEntity.ok(productService.uploadProductPhoto(seller.getId(), id, file));
    }
}
