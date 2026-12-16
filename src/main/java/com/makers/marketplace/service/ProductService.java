package com.makers.marketplace.service;

import com.makers.marketplace.domain.Product;
import com.makers.marketplace.domain.ProductStatus;
import com.makers.marketplace.domain.Role;
import com.makers.marketplace.domain.User;
import com.makers.marketplace.dto.ProductDtos.*;
import com.makers.marketplace.exception.BadRequestException;
import com.makers.marketplace.exception.ConflictException;
import com.makers.marketplace.exception.ForbiddenOperationException;
import com.makers.marketplace.exception.ResourceNotFoundException;
import com.makers.marketplace.repository.ProductRepository;
import com.makers.marketplace.repository.UserRepository;
import jakarta.persistence.criteria.JoinType;
import jakarta.persistence.criteria.Predicate;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

@Service
public class ProductService {

    private final ProductRepository productRepository;
    private final UserRepository userRepository;
    private final FileStorageService fileStorageService;

    public ProductService(ProductRepository productRepository,
                          UserRepository userRepository,
                          FileStorageService fileStorageService) {
        this.productRepository = productRepository;
        this.userRepository = userRepository;
        this.fileStorageService = fileStorageService;
    }

    @Transactional(readOnly = true)
    public Page<ProductResponse> searchPublishedProducts(
            String category,
            BigDecimal minPrice,
            BigDecimal maxPrice,
            String query,
            Pageable pageable) {

        if (minPrice != null && maxPrice != null && minPrice.compareTo(maxPrice) > 0) {
            throw new BadRequestException("minPrice cannot be greater than maxPrice");
        }

        Specification<Product> spec = (root, criteriaQuery, cb) -> {
            if (Long.class != criteriaQuery.getResultType() && long.class != criteriaQuery.getResultType()) {
                root.fetch("seller", JoinType.INNER);
            }
            List<Predicate> predicates = new ArrayList<>();
            predicates.add(cb.equal(root.get("status"), ProductStatus.PUBLISHED));

            if (category != null && !category.isBlank()) {
                predicates.add(cb.equal(cb.lower(root.get("category")), category.trim().toLowerCase()));
            }
            if (minPrice != null) {
                predicates.add(cb.greaterThanOrEqualTo(root.get("price"), minPrice));
            }
            if (maxPrice != null) {
                predicates.add(cb.lessThanOrEqualTo(root.get("price"), maxPrice));
            }
            if (query != null && !query.isBlank()) {
                String pattern = "%" + query.trim().toLowerCase() + "%";
                predicates.add(cb.or(
                        cb.like(cb.lower(root.get("title")), pattern),
                        cb.like(cb.lower(root.get("description")), pattern)
                ));
            }
            return cb.and(predicates.toArray(Predicate[]::new));
        };

        return productRepository.findAll(spec, pageable).map(ProductService::toResponse);
    }

    @Transactional(readOnly = true)
    public ProductResponse getPublishedProduct(Long productId) {
        Product product = productRepository.findByIdWithSeller(productId)
                .orElseThrow(() -> new ResourceNotFoundException("Product not found: " + productId));
        if (product.getStatus() != ProductStatus.PUBLISHED) {
            throw new ResourceNotFoundException("Product not found: " + productId);
        }
        return toResponse(product);
    }

    @Transactional(readOnly = true)
    public Page<ProductResponse> getSellerProducts(Long sellerId, ProductStatus status, Pageable pageable) {
        Page<Product> page = status != null
                ? productRepository.findBySellerIdAndStatus(sellerId, status, pageable)
                : productRepository.findBySellerId(sellerId, pageable);
        return page.map(ProductService::toResponse);
    }

    @Transactional(readOnly = true)
    public ProductResponse getSellerProduct(Long sellerId, Long productId) {
        Product product = getOwnedProduct(sellerId, productId);
        return toResponse(product);
    }

    @Transactional
    public ProductResponse createProduct(Long sellerId, ProductCreateRequest request) {
        User seller = userRepository.findById(sellerId)
                .orElseThrow(() -> new ResourceNotFoundException("Seller not found"));
        if (seller.getRole() != Role.SELLER) {
            throw new ForbiddenOperationException("Only sellers can create product listings");
        }

        ProductStatus initialStatus = request.status() != null ? request.status() : ProductStatus.DRAFT;
        if (initialStatus == ProductStatus.ARCHIVED) {
            throw new BadRequestException("Cannot create a product directly in ARCHIVED status");
        }

        Product product = new Product(
                seller,
                request.title(),
                request.description(),
                request.category(),
                request.price(),
                request.stockQuantity(),
                request.photoUrl(),
                initialStatus
        );
        return toResponse(productRepository.save(product));
    }

    @Transactional
    public ProductResponse updateProduct(Long sellerId, Long productId, ProductUpdateRequest request) {
        Product product = getOwnedProduct(sellerId, productId);
        if (product.getStatus() == ProductStatus.ARCHIVED) {
            throw new ConflictException("PRODUCT_ARCHIVED", "Archived products cannot be edited");
        }

        product.setTitle(request.title());
        product.setDescription(request.description());
        product.setCategory(request.category());
        product.setPrice(request.price());
        product.setStockQuantity(request.stockQuantity());
        if (request.photoUrl() != null) {
            product.setPhotoUrl(request.photoUrl());
        }
        return toResponse(productRepository.save(product));
    }

    @Transactional
    public ProductResponse updateProductStatus(Long sellerId, Long productId, ProductStatus targetStatus) {
        Product product = getOwnedProduct(sellerId, productId);
        ProductStatus current = product.getStatus();

        if (current == targetStatus) {
            return toResponse(product);
        }
        if (current == ProductStatus.ARCHIVED) {
            throw new ConflictException("INVALID_STATUS_TRANSITION",
                    "Archived listings cannot transition back to " + targetStatus);
        }

        product.setStatus(targetStatus);
        return toResponse(productRepository.save(product));
    }

    @Transactional
    public ProductResponse uploadProductPhoto(Long sellerId, Long productId, MultipartFile file) {
        Product product = getOwnedProduct(sellerId, productId);
        if (product.getStatus() == ProductStatus.ARCHIVED) {
            throw new ConflictException("PRODUCT_ARCHIVED", "Cannot upload a photo for an archived product");
        }
        String storedFilename = fileStorageService.storeImage(file);
        product.setPhotoUrl("/api/files/" + storedFilename);
        return toResponse(productRepository.save(product));
    }

    private Product getOwnedProduct(Long sellerId, Long productId) {
        Product product = productRepository.findByIdWithSeller(productId)
                .orElseThrow(() -> new ResourceNotFoundException("Product not found: " + productId));
        if (!product.getSeller().getId().equals(sellerId)) {
            throw new ForbiddenOperationException("You do not own product " + productId);
        }
        return product;
    }

    public static ProductResponse toResponse(Product p) {
        return new ProductResponse(
                p.getId(),
                p.getSeller().getId(),
                p.getSeller().getFullName(),
                p.getSeller().getStoreName(),
                p.getTitle(),
                p.getDescription(),
                p.getCategory(),
                p.getPrice(),
                p.getStockQuantity(),
                p.getPhotoUrl(),
                p.getStatus(),
                p.getCreatedAt(),
                p.getUpdatedAt()
        );
    }
}
