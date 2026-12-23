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
        Instant updatedAt
    ) {
        public static ProductImageDto from(ProductImage img) {
            String ver = img.getUpdatedAt() != null ? "?v=" + img.getUpdatedAt().toEpochMilli() : "";
            return new ProductImageDto(
                img.getId(),
                img.getImageRole(),
                img.getSortOrder(),
                "/api/products/images/" + img.getId() + ver,
                img.getOriginalFilename(),
                img.getContentType(),
                img.getFileSizeBytes(),
                img.getCreatedAt(),
                img.getUpdatedAt()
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
        Instant updatedAt
    ) {}

    public record UpsertProductRequest(
        @NotBlank(message = "SKU is required")
        @Size(max = 60, message = "SKU must be at most 60 characters")
        String sku,

        @NotBlank(message = "Item name is required")
        @Size(max = 180, message = "Item name must be at most 180 characters")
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
        Integer reorderLevel
    ) {}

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
}
