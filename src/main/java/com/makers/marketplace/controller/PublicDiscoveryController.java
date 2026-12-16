package com.makers.marketplace.controller;

import com.makers.marketplace.dto.ProductDtos.ProductResponse;
import com.makers.marketplace.service.FileStorageService;
import com.makers.marketplace.service.ProductService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.core.io.Resource;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.util.Map;

@RestController
@RequestMapping("/api")
@Tag(name = "Public Discovery", description = "Browse published handmade products and serve product photos")
public class PublicDiscoveryController {

    private final ProductService productService;
    private final FileStorageService fileStorageService;

    public PublicDiscoveryController(ProductService productService, FileStorageService fileStorageService) {
        this.productService = productService;
        this.fileStorageService = fileStorageService;
    }

    @GetMapping("/health")
    @Operation(summary = "Service health check")
    public ResponseEntity<Map<String, String>> health() {
        return ResponseEntity.ok(Map.of("status", "UP"));
    }

    @GetMapping("/products")
    @Operation(summary = "Search and filter published products by category, price range, or keyword")
    public ResponseEntity<Page<ProductResponse>> listProducts(
            @RequestParam(required = false) String category,
            @RequestParam(required = false) BigDecimal minPrice,
            @RequestParam(required = false) BigDecimal maxPrice,
            @RequestParam(required = false) String q,
            @PageableDefault(size = 20, sort = "createdAt", direction = Sort.Direction.DESC) Pageable pageable) {
        return ResponseEntity.ok(productService.searchPublishedProducts(category, minPrice, maxPrice, q, pageable));
    }

    @GetMapping("/products/{id}")
    @Operation(summary = "Get a single published product by ID")
    public ResponseEntity<ProductResponse> getProduct(@PathVariable Long id) {
        return ResponseEntity.ok(productService.getPublishedProduct(id));
    }

    @GetMapping("/files/{filename:.+}")
    @Operation(summary = "Download an uploaded product photo")
    public ResponseEntity<Resource> serveFile(@PathVariable String filename) {
        FileStorageService.LoadedFile loaded = fileStorageService.loadAsResource(filename);
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(loaded.contentType()))
                .body(loaded.resource());
    }
}
