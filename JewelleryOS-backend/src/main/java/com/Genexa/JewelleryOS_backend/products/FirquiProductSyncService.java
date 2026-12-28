package com.Genexa.JewelleryOS_backend.products;

import com.Genexa.JewelleryOS_backend.common.ResourceNotFoundException;
import com.Genexa.JewelleryOS_backend.goldrates.GoldRate;
import com.Genexa.JewelleryOS_backend.goldrates.GoldRateService;
import com.Genexa.JewelleryOS_backend.organization.Organization;
import com.Genexa.JewelleryOS_backend.organization.OrganizationRepository;
import com.Genexa.JewelleryOS_backend.products.FirquiProductSyncClient.FirquiProductRemovalPayload;
import com.Genexa.JewelleryOS_backend.products.FirquiProductSyncClient.FirquiProductSyncPayload;
import com.Genexa.JewelleryOS_backend.products.FirquiProductSyncClient.FirquiSyncResult;
import com.Genexa.JewelleryOS_backend.products.ProductManagementDtos.ProductImageDto;
import com.Genexa.JewelleryOS_backend.sales.BillingCalculationService;
import com.Genexa.JewelleryOS_backend.sales.BillingCalculationService.LineCalculation;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
public class FirquiProductSyncService {

    private static final List<FirquiSyncStatus> RETRYABLE_STATUSES = List.of(
        FirquiSyncStatus.PENDING,
        FirquiSyncStatus.FAILED,
        FirquiSyncStatus.PENDING_REMOVAL,
        FirquiSyncStatus.REMOVAL_FAILED
    );

    private final ProductRepository productRepository;
    private final ProductImageRepository productImageRepository;
    private final OrganizationRepository organizationRepository;
    private final GoldRateService goldRateService;
    private final BillingCalculationService calculationService;
    private final FirquiProductSyncClient syncClient;
    private final boolean productsSyncEnabled;
    private final String firquiBaseUrl;

    @Autowired
    public FirquiProductSyncService(
        ProductRepository productRepository,
        ProductImageRepository productImageRepository,
        OrganizationRepository organizationRepository,
        GoldRateService goldRateService,
        BillingCalculationService calculationService,
        @Autowired(required = false) FirquiProductSyncClient syncClient,
        @Value("${app.integrations.firqui.products-sync-enabled:false}") boolean productsSyncEnabled,
        @Value("${app.integrations.firqui.base-url:}") String firquiBaseUrl
    ) {
        this.productRepository = productRepository;
        this.productImageRepository = productImageRepository;
        this.organizationRepository = organizationRepository;
        this.goldRateService = goldRateService;
        this.calculationService = calculationService;
        this.syncClient = syncClient;
        this.productsSyncEnabled = productsSyncEnabled;
        this.firquiBaseUrl = firquiBaseUrl == null ? "" : firquiBaseUrl.trim();
    }

    /**
     * Synchronizes a persisted product (active upsert or archived removal) to Firqui Jewels
     * without rolling back local PostgreSQL state.
     */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void trySync(Long organizationId, Long productId) {
        Product product = productRepository.findByIdAndOrganizationId(productId, organizationId)
            .orElseThrow(() -> new ResourceNotFoundException("Product not found: " + productId));

        if (!product.isActive() || product.getStatus() == ProductStatus.ARCHIVED) {
            syncRemovalInternal(product);
            return;
        }

        Instant now = Instant.now();
        if (product.getStatus() == ProductStatus.DRAFT) {
            product.setFirquiSyncStatus(FirquiSyncStatus.DRAFT);
            product.setFirquiLastError("Product is saved as a draft. Publish it to sync with Firqui Jewels.");
            product.setUpdatedAt(now);
            productRepository.save(product);
            return;
        }

        List<ProductImage> images = productImageRepository
            .findByOrganizationIdAndProductIdOrderBySortOrderAsc(organizationId, productId);
        ProductImageDto mainImage = images.stream()
            .filter(i -> i.getImageRole() == ProductImageRole.MAIN)
            .map(ProductImageDto::from)
            .findFirst()
            .orElse(null);

        if (mainImage == null) {
            product.setFirquiSyncStatus(FirquiSyncStatus.DRAFT);
            product.setFirquiLastError("Main product image is required before publishing to Firqui Jewels.");
            product.setUpdatedAt(now);
            productRepository.save(product);
            return;
        }

        if (syncClient == null && (!productsSyncEnabled || firquiBaseUrl.isEmpty())) {
            product.setFirquiSyncStatus(FirquiSyncStatus.PENDING);
            product.setFirquiLastError("Saved in JewelleryOS. Firqui Jewels sync pending backend connection.");
            product.setUpdatedAt(now);
            productRepository.save(product);
            return;
        }

        if (syncClient == null) {
            product.setFirquiSyncStatus(FirquiSyncStatus.PENDING);
            product.setFirquiLastError("Firqui Jewels product sync adapter is awaiting Firqui backend API configuration.");
            product.setUpdatedAt(now);
            productRepository.save(product);
            return;
        }

        List<ProductImageDto> refImages = images.stream()
            .filter(i -> i.getImageRole() == ProductImageRole.REFERENCE)
            .map(ProductImageDto::from)
            .toList();
        List<ProductImageDto> videos = images.stream()
            .filter(i -> i.getImageRole() == ProductImageRole.VIDEO)
            .map(ProductImageDto::from)
            .toList();

        BigDecimal sellingPrice = product.getSellingPrice() != null
            ? product.getSellingPrice()
            : computeSellingPrice(organizationId, product);

        FirquiProductSyncPayload payload = new FirquiProductSyncPayload(
            product.getId(),
            product.getSku(),
            product.getFirquiProductId(),
            product.getName(),
            product.getCategory(),
            product.getMetalType(),
            product.getPurityCode(),
            product.getGrossWeight(),
            product.getStoneWeight(),
            product.getNetWeight(),
            product.getMakingChargePerGram(),
            product.getWastagePercent(),
            product.getStoneCharges(),
            sellingPrice,
            product.getAvailableQty(),
            product.isActive() && product.getStatus() == ProductStatus.PUBLISHED && product.getAvailableQty() >= 0,
            mainImage,
            refImages,
            product.getCollection(),
            product.getDescription(),
            product.getMaterial(),
            product.getGemstone(),
            ProductRichTextSanitizer.fromJsonArray(product.getMeasurementsJson()),
            product.getColor(),
            product.getProductDetailsDescription(),
            ProductRichTextSanitizer.fromJsonArray(product.getHighlightsJson()),
            product.getComparePrice(),
            product.getAvailability(),
            product.getRestockDate(),
            product.getTags(),
            product.getStatus(),
            videos
        );

        try {
            FirquiSyncResult result = syncClient.syncProduct(payload);
            product.setFirquiSyncAttempts((product.getFirquiSyncAttempts() == null ? 0 : product.getFirquiSyncAttempts()) + 1);
            if (result != null && result.status() == FirquiSyncStatus.SYNCED) {
                if (result.externalProductId() != null && !result.externalProductId().isBlank()) {
                    product.setFirquiProductId(result.externalProductId().trim());
                }
                product.setFirquiSyncStatus(FirquiSyncStatus.SYNCED);
                product.setFirquiLastSyncedAt(now);
                product.setFirquiLastError(null);
            } else if (result != null && result.status() == FirquiSyncStatus.PENDING) {
                product.setFirquiSyncStatus(FirquiSyncStatus.PENDING);
                product.setFirquiLastError(result.message());
            } else {
                product.setFirquiSyncStatus(FirquiSyncStatus.FAILED);
                product.setFirquiLastError(result != null && result.message() != null
                    ? result.message()
                    : "Firqui Jewels synchronization failed.");
            }
        } catch (Exception ex) {
            product.setFirquiSyncAttempts((product.getFirquiSyncAttempts() == null ? 0 : product.getFirquiSyncAttempts()) + 1);
            product.setFirquiSyncStatus(FirquiSyncStatus.FAILED);
            product.setFirquiLastError(ex.getMessage() == null ? "Firqui sync error" : ex.getMessage());
        }
        product.setUpdatedAt(now);
        productRepository.save(product);
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void trySyncRemoval(Long organizationId, Long productId) {
        Product product = productRepository.findByIdAndOrganizationId(productId, organizationId)
            .orElseThrow(() -> new ResourceNotFoundException("Product not found: " + productId));
        syncRemovalInternal(product);
    }

    public int retryPendingSyncs(Long organizationId) {
        List<Product> pending = productRepository.findByOrganizationIdAndFirquiSyncStatusIn(organizationId, RETRYABLE_STATUSES);
        for (Product p : pending) {
            trySync(organizationId, p.getId());
        }
        return pending.size();
    }

    private void syncRemovalInternal(Product product) {
        Instant now = Instant.now();
        if (product.getFirquiSyncStatus() == FirquiSyncStatus.REMOVED) {
            return;
        }
        if (product.getFirquiProductId() == null && product.getFirquiSyncStatus() == FirquiSyncStatus.DRAFT) {
            product.setFirquiSyncStatus(FirquiSyncStatus.REMOVED);
            product.setFirquiLastError(null);
            product.setUpdatedAt(now);
            productRepository.save(product);
            return;
        }
        if (syncClient == null) {
            product.setFirquiSyncStatus(FirquiSyncStatus.PENDING_REMOVAL);
            product.setFirquiLastError("Removed in JewelleryOS. Firqui Jewels unpublish pending backend connection.");
            product.setUpdatedAt(now);
            productRepository.save(product);
            return;
        }

        FirquiProductRemovalPayload payload = new FirquiProductRemovalPayload(
            product.getId(),
            product.getSku(),
            product.getFirquiProductId()
        );
        try {
            FirquiSyncResult result = syncClient.removeOrUnpublishProduct(payload);
            product.setFirquiSyncAttempts((product.getFirquiSyncAttempts() == null ? 0 : product.getFirquiSyncAttempts()) + 1);
            if (result != null && (result.status() == FirquiSyncStatus.REMOVED || result.status() == FirquiSyncStatus.SYNCED)) {
                product.setFirquiSyncStatus(FirquiSyncStatus.REMOVED);
                product.setFirquiLastSyncedAt(now);
                product.setFirquiLastError(null);
            } else if (result != null && (result.status() == FirquiSyncStatus.PENDING_REMOVAL || result.status() == FirquiSyncStatus.PENDING)) {
                product.setFirquiSyncStatus(FirquiSyncStatus.PENDING_REMOVAL);
                product.setFirquiLastError(result.message());
            } else {
                product.setFirquiSyncStatus(FirquiSyncStatus.REMOVAL_FAILED);
                product.setFirquiLastError(result != null && result.message() != null
                    ? result.message()
                    : "Firqui Jewels removal synchronization failed.");
            }
        } catch (Exception ex) {
            product.setFirquiSyncAttempts((product.getFirquiSyncAttempts() == null ? 0 : product.getFirquiSyncAttempts()) + 1);
            product.setFirquiSyncStatus(FirquiSyncStatus.REMOVAL_FAILED);
            product.setFirquiLastError(ex.getMessage() == null ? "Firqui removal error" : ex.getMessage());
        }
        product.setUpdatedAt(now);
        productRepository.save(product);
    }

    private BigDecimal computeSellingPrice(Long organizationId, Product product) {
        Organization org = organizationRepository.findByIdAndActiveTrue(organizationId)
            .orElseThrow(() -> new ResourceNotFoundException("Organization not found"));
        Map<String, GoldRate> rates = goldRateService.getCurrentRateMap(organizationId);
        GoldRate rate = rates.get(product.getPurityCode().toUpperCase());
        if (rate == null) {
            return BigDecimal.ZERO;
        }
        BigDecimal gstPct = product.getTaxRatePercent() != null ? product.getTaxRatePercent() : org.getGstRatePct();
        LineCalculation calc = calculationService.calculateLine(product, rate.getRatePerGram(), BigDecimal.ZERO, gstPct, 1);
        return calc.unitTotal();
    }
}
