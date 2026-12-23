package com.Genexa.JewelleryOS_backend.products;

import com.Genexa.JewelleryOS_backend.products.ProductManagementDtos.ProductImageDto;
import java.math.BigDecimal;
import java.util.List;

/**
 * Integration contract for synchronizing JewelleryOS products, images, and removals with Firqui Jewels.
 * Concrete transport endpoints are intentionally NOT guessed until Firqui backend files are inspected.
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
        List<ProductImageDto> referenceImages
    ) {}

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
