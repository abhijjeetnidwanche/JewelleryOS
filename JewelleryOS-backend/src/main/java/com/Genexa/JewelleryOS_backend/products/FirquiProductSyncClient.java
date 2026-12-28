package com.Genexa.JewelleryOS_backend.products;

import com.Genexa.JewelleryOS_backend.products.ProductManagementDtos.ProductImageDto;
import java.math.BigDecimal;
import java.util.List;

/**
 * Integration contract for synchronizing JewelleryOS products, images, videos, and removals with Firqui Jewels.
 */
public interface FirquiProductSyncClient {

    record FirquiProductSyncPayload(
        Long jewelleryOsProductId,
        String sku,
        String existingFirquiProductId,
        String name,
        String category,
        String metalType,
        String purityCode,
        BigDecimal grossWeight,
        BigDecimal stoneWeight,
        BigDecimal netWeight,
        BigDecimal makingChargePerGram,
        BigDecimal wastagePercent,
        BigDecimal stoneCharges,
        BigDecimal sellingPrice,
        Integer availableQty,
        boolean visibleOnStorefront,
        ProductImageDto mainImage,
        List<ProductImageDto> referenceImages,
        String collection,
        String description,
        String material,
        String gemstone,
        List<String> measurement,
        String color,
        String productDetailsDescription,
        List<String> productDetailsHighlights,
        BigDecimal comparePrice,
        String availability,
        String restockDate,
        String tags,
        ProductStatus status,
        List<ProductImageDto> videos
    ) {
        public FirquiProductSyncPayload(
            Long jewelleryOsProductId,
            String sku,
            String existingFirquiProductId,
            String name,
            String category,
            String metalType,
            String purityCode,
            BigDecimal grossWeight,
            BigDecimal stoneWeight,
            BigDecimal netWeight,
            BigDecimal makingChargePerGram,
            BigDecimal wastagePercent,
            BigDecimal stoneCharges,
            BigDecimal sellingPrice,
            Integer availableQty,
            boolean visibleOnStorefront,
            ProductImageDto mainImage,
            List<ProductImageDto> referenceImages
        ) {
            this(
                jewelleryOsProductId, sku, existingFirquiProductId, name, category, metalType, purityCode,
                grossWeight, stoneWeight, netWeight, makingChargePerGram, wastagePercent, stoneCharges,
                sellingPrice, availableQty, visibleOnStorefront, mainImage, referenceImages,
                null, null, null, null, List.of(), null, null, List.of(),
                null, "In Stock", null, null, ProductStatus.PUBLISHED, List.of()
            );
        }
    }

    record FirquiProductRemovalPayload(
        Long jewelleryOsProductId,
        String sku,
        String existingFirquiProductId
    ) {}

    record FirquiSyncResult(
        FirquiSyncStatus status,
        String externalProductId,
        String message
    ) {
        public static FirquiSyncResult synced(String externalProductId) {
            return new FirquiSyncResult(FirquiSyncStatus.SYNCED, externalProductId, null);
        }

        public static FirquiSyncResult removed(String externalProductId) {
            return new FirquiSyncResult(FirquiSyncStatus.REMOVED, externalProductId, null);
        }

        public static FirquiSyncResult pending(String reason) {
            return new FirquiSyncResult(FirquiSyncStatus.PENDING, null, reason);
        }

        public static FirquiSyncResult failed(String reason) {
            return new FirquiSyncResult(FirquiSyncStatus.FAILED, null, reason);
        }
    }

    FirquiSyncResult syncProduct(FirquiProductSyncPayload payload);

    default FirquiSyncResult removeOrUnpublishProduct(FirquiProductRemovalPayload payload) {
        return new FirquiSyncResult(
            FirquiSyncStatus.PENDING_REMOVAL,
            payload.existingFirquiProductId(),
            "Firqui Jewels removal adapter is not configured yet."
        );
    }
}
