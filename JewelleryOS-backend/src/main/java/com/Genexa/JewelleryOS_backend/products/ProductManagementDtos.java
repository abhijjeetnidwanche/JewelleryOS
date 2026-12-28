package com.Genexa.JewelleryOS_backend.products;

import jakarta.validation.constraints.*;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

public final class ProductManagementDtos {
    private ProductManagementDtos() {}

    public record ProductImageDto(
        Long id,
        ProductImageRole role,
        Integer sortOrder,
        String url,
        String originalFilename,
        String contentType,
        Long fileSizeBytes,
        Instant createdAt,
        Instant updatedAt,
        String mediaType
    ) {
        public ProductImageDto(
            Long id,
            ProductImageRole role,
            Integer sortOrder,
            String url,
            String originalFilename,
            String contentType,
            Long fileSizeBytes,
            Instant createdAt,
            Instant updatedAt
        ) {
            this(id, role, sortOrder, url, originalFilename, contentType, fileSizeBytes, createdAt, updatedAt,
                contentType != null && contentType.startsWith("video/") ? "video" : "image");
        }

        public static ProductImageDto from(ProductImage img) {
            String ver = img.getUpdatedAt() != null ? "?v=" + img.getUpdatedAt().toEpochMilli() : "";
            String mt = img.getMediaType() != null && !img.getMediaType().isBlank()
                ? img.getMediaType()
                : (img.getContentType() != null && img.getContentType().startsWith("video/") ? "video" : "image");
            return new ProductImageDto(
                img.getId(),
                img.getImageRole(),
                img.getSortOrder(),
                "/api/products/images/" + img.getId() + ver,
                img.getOriginalFilename(),
                img.getContentType(),
                img.getFileSizeBytes(),
                img.getCreatedAt(),
                img.getUpdatedAt(),
                mt
            );
        }
    }

    public record ProductManagementDto(
        Long id,
        String sku,
        String name,
        String category,
        String metalType,
        String purityCode,
        BigDecimal grossWeight,
        BigDecimal stoneWeight,
        BigDecimal netWeight,
        BigDecimal stoneCharges,
        BigDecimal makingChargePerGram,
        BigDecimal wastagePercent,
        BigDecimal costPrice,
        Integer availableQty,
        Integer reorderLevel,
        BigDecimal goldRate,
        BigDecimal sellingPrice,
        ProductImageDto mainImage,
        List<ProductImageDto> referenceImages,
        String firquiProductId,
        FirquiSyncStatus firquiSyncStatus,
        Instant firquiLastSyncedAt,
        String firquiLastError,
        Integer firquiSyncAttempts,
        Instant createdAt,
        Instant updatedAt,
        String collection,
        String description,
        String material,
        String gemstone,
        List<String> measurement,
        String color,
        String productDetailsDescription,
        List<String> productDetailsHighlights,
        BigDecimal comparePrice,
        BigDecimal calculatedSellingPrice,
        String availability,
        String restockDate,
        String tags,
        ProductStatus status,
        boolean active,
        Instant archivedAt,
        List<ProductImageDto> videos
    ) {
        public ProductManagementDto(
            Long id,
            String sku,
            String name,
            String category,
            String metalType,
            String purityCode,
            BigDecimal grossWeight,
            BigDecimal stoneWeight,
            BigDecimal netWeight,
            BigDecimal stoneCharges,
            BigDecimal makingChargePerGram,
            BigDecimal wastagePercent,
            BigDecimal costPrice,
            Integer availableQty,
            Integer reorderLevel,
            BigDecimal goldRate,
            BigDecimal sellingPrice,
            ProductImageDto mainImage,
            List<ProductImageDto> referenceImages,
            String firquiProductId,
            FirquiSyncStatus firquiSyncStatus,
            Instant firquiLastSyncedAt,
            String firquiLastError,
            Integer firquiSyncAttempts,
            Instant createdAt,
            Instant updatedAt
        ) {
            this(
                id, sku, name, category, metalType, purityCode,
                grossWeight, stoneWeight, netWeight, stoneCharges, makingChargePerGram, wastagePercent, costPrice,
                availableQty, reorderLevel, goldRate, sellingPrice, mainImage, referenceImages,
                firquiProductId, firquiSyncStatus, firquiLastSyncedAt, firquiLastError, firquiSyncAttempts,
                createdAt, updatedAt,
                null, null, null, null, List.of(), null, null, List.of(),
                null, sellingPrice, "In Stock", null, null, ProductStatus.PUBLISHED, true, null, List.of()
            );
        }
    }

    public record UpsertProductRequest(
        @Size(max = 60, message = "SKU must be at most 60 characters")
        String sku,

        @NotBlank(message = "Item name is required")
        @Size(min = 2, max = 180, message = "Item name must be between 2 and 180 characters")
        String name,

        @Size(max = 80, message = "Category must be at most 80 characters")
        String category,

        @NotBlank(message = "Metal and purity is required")
        @Size(max = 20, message = "Purity code must be at most 20 characters")
        String purityCode,

        @NotNull(message = "Gross weight is required")
        @DecimalMin(value = "0.000", message = "Gross weight cannot be negative")
        BigDecimal grossWeight,

        @NotNull(message = "Stone weight is required")
        @DecimalMin(value = "0.000", message = "Stone weight cannot be negative")
        BigDecimal stoneWeight,

        @NotNull(message = "Stone value is required")
        @DecimalMin(value = "0.00", message = "Stone value cannot be negative")
        BigDecimal stoneCharges,

        @NotNull(message = "Making charges are required")
        @DecimalMin(value = "0.00", message = "Making charges cannot be negative")
        BigDecimal makingChargePerGram,

        @NotNull(message = "Wastage percentage is required")
        @DecimalMin(value = "0.00", message = "Wastage percentage cannot be negative")
        @DecimalMax(value = "100.00", message = "Wastage percentage cannot exceed 100")
        BigDecimal wastagePercent,

        @NotNull(message = "Cost price is required")
        @DecimalMin(value = "0.00", message = "Cost price cannot be negative")
        BigDecimal costPrice,

        @NotNull(message = "Quantity on hand is required")
        @Min(value = 0, message = "Quantity on hand cannot be negative")
        Integer availableQty,

        @NotNull(message = "Reorder point is required")
        @Min(value = 0, message = "Reorder point cannot be negative")
        Integer reorderLevel,

        @Size(max = 120, message = "Collection must be at most 120 characters")
        String collection,

        @Size(max = 20000, message = "Description is too long")
        String description,

        @Size(max = 200, message = "Material must be at most 200 characters")
        String material,

        @Size(max = 200, message = "Gemstone must be at most 200 characters")
        String gemstone,

        List<String> measurement,

        @Size(max = 200, message = "Color must be at most 200 characters")
        String color,

        @Size(max = 20000, message = "Product details are too long")
        String productDetailsDescription,

        List<String> productDetailsHighlights,

        @DecimalMin(value = "0.00", message = "Selling price cannot be negative")
        BigDecimal sellingPrice,

        @DecimalMin(value = "0.00", message = "Compare-at price cannot be negative")
        BigDecimal comparePrice,

        @Size(max = 30)
        String availability,

        @Size(max = 20)
        String restockDate,

        @Size(max = 500, message = "Tags must be at most 500 characters")
        String tags,

        ProductStatus status
    ) {
        public UpsertProductRequest(
            String sku,
            String name,
            String category,
            String purityCode,
            BigDecimal grossWeight,
            BigDecimal stoneWeight,
            BigDecimal stoneCharges,
            BigDecimal makingChargePerGram,
            BigDecimal wastagePercent,
            BigDecimal costPrice,
            Integer availableQty,
            Integer reorderLevel
        ) {
            this(
                sku, name, category, purityCode, grossWeight, stoneWeight, stoneCharges,
                makingChargePerGram, wastagePercent, costPrice, availableQty, reorderLevel,
                null, null, null, null, null, null, null, null,
                null, null, "In Stock", null, null, ProductStatus.PUBLISHED
            );
        }
    }

    public record ReceiveStockRequest(
        @NotNull(message = "Quantity is required")
        @Min(value = 1, message = "Quantity to receive must be at least 1")
        Integer quantity,

        @Size(max = 300)
        String notes
    ) {}

    public record RemoveProductResponse(
        Long id,
        String sku,
        String name,
        boolean archived,
        Instant archivedAt,
        FirquiSyncStatus firquiSyncStatus,
        String firquiProductId,
        String firquiLastError,
        boolean historicalRecordsPreserved
    ) {}

    public record NextSkuResponse(String sku) {}

    public record SkuValidationResponse(
        String sku,
        boolean valid,
        boolean available,
        String message
    ) {}

    public record UpdateStatusRequest(
        @NotNull(message = "Status is required")
        ProductStatus status
    ) {}

    public record ReorderMediaRequest(
        @NotNull(message = "Media IDs are required")
        List<Long> mediaIds
    ) {}

    public record CatalogOptionsDto(
        List<String> categories,
        List<String> collections
    ) {}
}
