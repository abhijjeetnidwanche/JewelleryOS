package com.Genexa.JewelleryOS_backend.products;

import com.Genexa.JewelleryOS_backend.common.BusinessException;
import com.Genexa.JewelleryOS_backend.common.ResourceNotFoundException;
import com.Genexa.JewelleryOS_backend.goldrates.GoldRate;
import com.Genexa.JewelleryOS_backend.goldrates.GoldRateService;
import com.Genexa.JewelleryOS_backend.inventory.InventoryMovement;
import com.Genexa.JewelleryOS_backend.inventory.InventoryMovementRepository;
import com.Genexa.JewelleryOS_backend.organization.Organization;
import com.Genexa.JewelleryOS_backend.organization.OrganizationRepository;
import com.Genexa.JewelleryOS_backend.products.ProductImageStorageService.StoredImageFile;
import com.Genexa.JewelleryOS_backend.products.ProductManagementDtos.ProductImageDto;
import com.Genexa.JewelleryOS_backend.products.ProductManagementDtos.ProductManagementDto;
import com.Genexa.JewelleryOS_backend.products.ProductManagementDtos.ReceiveStockRequest;
import com.Genexa.JewelleryOS_backend.products.ProductManagementDtos.RemoveProductResponse;
import com.Genexa.JewelleryOS_backend.products.ProductManagementDtos.UpsertProductRequest;
import com.Genexa.JewelleryOS_backend.sales.BillingCalculationService;
import com.Genexa.JewelleryOS_backend.sales.BillingCalculationService.LineCalculation;
import com.Genexa.JewelleryOS_backend.security.TenantPrincipal;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.util.*;
import java.util.stream.Collectors;
import org.springframework.core.io.Resource;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

@Service
public class ProductService {

    private final ProductRepository productRepository;
    private final ProductImageRepository productImageRepository;
    private final ProductImageStorageService imageStorageService;
    private final GoldRateService goldRateService;
    private final OrganizationRepository organizationRepository;
    private final BillingCalculationService calculationService;
    private final InventoryMovementRepository movementRepository;

    public ProductService(
        ProductRepository productRepository,
        ProductImageRepository productImageRepository,
        ProductImageStorageService imageStorageService,
        GoldRateService goldRateService,
        OrganizationRepository organizationRepository,
        BillingCalculationService calculationService,
        InventoryMovementRepository movementRepository
    ) {
        this.productRepository = productRepository;
        this.productImageRepository = productImageRepository;
        this.imageStorageService = imageStorageService;
        this.goldRateService = goldRateService;
        this.organizationRepository = organizationRepository;
        this.calculationService = calculationService;
        this.movementRepository = movementRepository;
    }

    @Transactional(readOnly = true)
    public List<ProductManagementDto> listProducts(TenantPrincipal principal, String query) {
        String q = query == null ? "" : query.trim();
        List<Product> products = q.isEmpty()
            ? productRepository.findByOrganizationIdAndBranchIdAndActiveTrueOrderBySkuAsc(principal.organizationId(), principal.branchId())
            : productRepository.search(principal.organizationId(), principal.branchId(), q);
        if (products.isEmpty()) {
            return List.of();
        }
        Organization org = organizationRepository.findByIdAndActiveTrue(principal.organizationId())
            .orElseThrow(() -> new ResourceNotFoundException("Organization not found"));
        Map<String, GoldRate> rates = goldRateService.getCurrentRateMap(principal.organizationId());
        List<Long> ids = products.stream().map(Product::getId).toList();
        Map<Long, List<ProductImage>> imagesByProduct = productImageRepository
            .findByOrganizationIdAndProductIdInOrderByProductIdAscSortOrderAsc(principal.organizationId(), ids)
            .stream()
            .collect(Collectors.groupingBy(ProductImage::getProductId));

        return products.stream()
            .map(p -> toDto(p, imagesByProduct.getOrDefault(p.getId(), List.of()), rates, org.getGstRatePct()))
            .toList();
    }

    @Transactional(readOnly = true)
    public ProductManagementDto getProduct(TenantPrincipal principal, Long productId) {
        Product product = requireBranchProduct(principal, productId);
        return mapToManagementDto(principal, product);
    }

    @Transactional(readOnly = true)
    public ProductManagementDto getProductAnyState(TenantPrincipal principal, Long productId) {
        Product product = productRepository
            .findByIdAndOrganizationIdAndBranchId(productId, principal.organizationId(), principal.branchId())
            .orElseThrow(() -> new ResourceNotFoundException("Product not found: " + productId));
        return mapToManagementDto(principal, product);
    }

    private ProductManagementDto mapToManagementDto(TenantPrincipal principal, Product product) {
        Organization org = organizationRepository.findByIdAndActiveTrue(principal.organizationId())
            .orElseThrow(() -> new ResourceNotFoundException("Organization not found"));
        Map<String, GoldRate> rates = goldRateService.getCurrentRateMap(principal.organizationId());
        List<ProductImage> images = productImageRepository
            .findByOrganizationIdAndProductIdOrderBySortOrderAsc(principal.organizationId(), product.getId());
        return toDto(product, images, rates, org.getGstRatePct());
    }

    @Transactional
    public ProductManagementDto createProduct(TenantPrincipal principal, UpsertProductRequest req) {
        String sku = normalizeSku(req.sku());
        if (productRepository.findByOrganizationIdAndSkuIgnoreCaseAndActiveTrue(principal.organizationId(), sku).isPresent()) {
            throw new BusinessException(HttpStatus.CONFLICT, "DUPLICATE_SKU", "SKU " + sku + " already exists.");
        }

        GoldRate rate = goldRateService.requireCurrentRate(principal.organizationId(), req.purityCode().trim());
        BigDecimal gross = req.grossWeight().setScale(3, RoundingMode.HALF_UP);
        BigDecimal stone = req.stoneWeight().setScale(3, RoundingMode.HALF_UP);
        validateWeights(gross, stone);

        Instant now = Instant.now();
        Product p = new Product();
        p.setOrganizationId(principal.organizationId());
        p.setBranchId(principal.branchId());
        p.setSku(sku);
        applyFields(p, req, rate, gross, stone, now);
        p.setFirquiSyncStatus(FirquiSyncStatus.DRAFT);
        p.setActive(true);
        p.setCreatedAt(now);

        Product saved;
        try {
            saved = productRepository.saveAndFlush(p);
        } catch (DataIntegrityViolationException ex) {
            throw new BusinessException(HttpStatus.CONFLICT, "DUPLICATE_SKU", "SKU " + sku + " already exists.");
        }

        if (saved.getAvailableQty() > 0) {
            recordMovement(principal, saved, "OPENING_STOCK", saved.getAvailableQty(), 0, saved.getAvailableQty(), "Initial product stock");
        }

        return getProduct(principal, saved.getId());
    }

    @Transactional
    public ProductManagementDto updateProduct(TenantPrincipal principal, Long productId, UpsertProductRequest req) {
        Product p = requireBranchProduct(principal, productId);
        String sku = normalizeSku(req.sku());
        Optional<Product> existingBySku = productRepository
            .findByOrganizationIdAndSkuIgnoreCaseAndActiveTrue(principal.organizationId(), sku);
        if (existingBySku.isPresent() && !existingBySku.get().getId().equals(productId)) {
            throw new BusinessException(HttpStatus.CONFLICT, "DUPLICATE_SKU", "SKU " + sku + " already exists.");
        }

        GoldRate rate = goldRateService.requireCurrentRate(principal.organizationId(), req.purityCode().trim());
        BigDecimal gross = req.grossWeight().setScale(3, RoundingMode.HALF_UP);
        BigDecimal stone = req.stoneWeight().setScale(3, RoundingMode.HALF_UP);
        validateWeights(gross, stone);

        int qtyBefore = p.getAvailableQty();
        int qtyAfter = req.availableQty();
        Instant now = Instant.now();

        p.setSku(sku);
        applyFields(p, req, rate, gross, stone, now);
        boolean hasMain = productImageRepository.existsByProductIdAndImageRole(p.getId(), ProductImageRole.MAIN);
        p.setFirquiSyncStatus(hasMain ? FirquiSyncStatus.PENDING : FirquiSyncStatus.DRAFT);

        try {
            productRepository.saveAndFlush(p);
        } catch (DataIntegrityViolationException ex) {
            throw new BusinessException(HttpStatus.CONFLICT, "DUPLICATE_SKU", "SKU " + sku + " already exists.");
        }

        if (qtyAfter != qtyBefore) {
            recordMovement(principal, p, "ADJUSTMENT", qtyAfter - qtyBefore, qtyBefore, qtyAfter, "Product edit stock update");
        }

        return getProduct(principal, p.getId());
    }

    @Transactional
    public ProductManagementDto receiveStock(TenantPrincipal principal, Long productId, ReceiveStockRequest req) {
        Product p = productRepository.findByIdForUpdate(principal.organizationId(), principal.branchId(), productId)
            .orElseThrow(() -> new ResourceNotFoundException("Product not found: " + productId));

        int before = p.getAvailableQty();
        int delta = req.quantity();
        int after = before + delta;

        p.setAvailableQty(after);
        p.setUpdatedAt(Instant.now());
        if (productImageRepository.existsByProductIdAndImageRole(p.getId(), ProductImageRole.MAIN)) {
            p.setFirquiSyncStatus(FirquiSyncStatus.PENDING);
        }
        productRepository.save(p);

        String notes = (req.notes() == null || req.notes().isBlank()) ? "Stock received via Products" : req.notes().trim();
        recordMovement(principal, p, "PURCHASE", delta, before, after, notes);
        return getProduct(principal, p.getId());
    }

    @Transactional
    public ProductImageDto uploadImage(
        TenantPrincipal principal,
        Long productId,
        ProductImageRole role,
        Integer slot,
        MultipartFile file
    ) {
        Product product = requireBranchProduct(principal, productId);
        int sortOrder = validateSlot(role, slot);

        StoredImageFile stored = imageStorageService.store(principal.organizationId(), productId, file);
        boolean savedToDb = false;
        String oldStorageKeyToDelete = null;
        try {
            Optional<ProductImage> dupChecksum = productImageRepository
                .findByProductIdAndSha256Checksum(productId, stored.sha256Checksum());
            if (dupChecksum.isPresent() && !dupChecksum.get().getSortOrder().equals(sortOrder)) {
                throw new BusinessException(HttpStatus.CONFLICT, "DUPLICATE_IMAGE",
                    "This image has already been uploaded to another slot for this product.");
            }

            Instant now = Instant.now();
            ProductImage entity = productImageRepository.findByProductIdAndSortOrder(productId, sortOrder)
                .orElseGet(ProductImage::new);

            if (entity.getId() != null && !entity.getStorageKey().equals(stored.storageKey())) {
                oldStorageKeyToDelete = entity.getStorageKey();
            }

            entity.setOrganizationId(principal.organizationId());
            entity.setProductId(productId);
            entity.setImageRole(role);
            entity.setSortOrder(sortOrder);
            entity.setStorageKey(stored.storageKey());
            entity.setOriginalFilename(stored.originalFilename());
            entity.setContentType(stored.contentType());
            entity.setFileSizeBytes(stored.sizeBytes());
            entity.setSha256Checksum(stored.sha256Checksum());
            if (entity.getCreatedAt() == null) {
                entity.setCreatedAt(now);
            }
            entity.setUpdatedAt(now);

            ProductImage saved = productImageRepository.saveAndFlush(entity);
            savedToDb = true;

            if (productImageRepository.existsByProductIdAndImageRole(productId, ProductImageRole.MAIN)) {
                product.setFirquiSyncStatus(FirquiSyncStatus.PENDING);
                product.setUpdatedAt(now);
                productRepository.save(product);
            }

            if (oldStorageKeyToDelete != null) {
                imageStorageService.deleteQuietly(oldStorageKeyToDelete);
            }
            return ProductImageDto.from(saved);
        } finally {
            if (!savedToDb) {
                imageStorageService.deleteQuietly(stored.storageKey());
            }
        }
    }

    @Transactional
    public void deleteImage(TenantPrincipal principal, Long productId, Long imageId) {
        Product product = requireBranchProduct(principal, productId);
        ProductImage image = productImageRepository
            .findByIdAndOrganizationIdAndProductId(imageId, principal.organizationId(), productId)
            .orElseThrow(() -> new ResourceNotFoundException("Product image not found: " + imageId));

        String storageKey = image.getStorageKey();
        productImageRepository.delete(image);
        productImageRepository.flush();

        boolean hasMain = productImageRepository.existsByProductIdAndImageRole(productId, ProductImageRole.MAIN);
        product.setFirquiSyncStatus(hasMain ? FirquiSyncStatus.PENDING : FirquiSyncStatus.DRAFT);
        if (!hasMain) {
            product.setFirquiLastError("Main product image is required before publishing to Firqui Jewels.");
        }
        product.setUpdatedAt(Instant.now());
        productRepository.save(product);

        imageStorageService.deleteQuietly(storageKey);
    }

    /**
     * Archives (soft-deletes) a product while preserving all historical sales, invoices,
     * inventory movements, and product image metadata.
     */
    @Transactional
    public RemoveProductResponse removeProduct(TenantPrincipal principal, Long productId) {
        Product product = productRepository
            .findByIdAnyStateForUpdate(principal.organizationId(), principal.branchId(), productId)
            .orElseThrow(() -> new ResourceNotFoundException("Product not found: " + productId));

        if (!product.isActive()) {
            throw new BusinessException(HttpStatus.CONFLICT, "PRODUCT_ALREADY_REMOVED",
                "Product " + product.getSku() + " has already been removed.");
        }

        Instant now = Instant.now();
        boolean needsRemoteRemoval = product.getFirquiProductId() != null
            || product.getFirquiSyncStatus() == FirquiSyncStatus.SYNCED
            || product.getFirquiSyncStatus() == FirquiSyncStatus.PENDING
            || product.getFirquiSyncStatus() == FirquiSyncStatus.FAILED;

        product.setActive(false);
        product.setArchivedAt(now);
        product.setUpdatedAt(now);
        if (needsRemoteRemoval) {
            product.setFirquiSyncStatus(FirquiSyncStatus.PENDING_REMOVAL);
        } else {
            product.setFirquiSyncStatus(FirquiSyncStatus.REMOVED);
            product.setFirquiLastError(null);
        }
        Product saved = productRepository.saveAndFlush(product);
        return toRemovalResponse(saved);
    }

    @Transactional(readOnly = true)
    public RemoveProductResponse getRemovalStatus(TenantPrincipal principal, Long productId) {
        Product product = productRepository
            .findByIdAndOrganizationIdAndBranchId(productId, principal.organizationId(), principal.branchId())
            .orElseThrow(() -> new ResourceNotFoundException("Product not found: " + productId));
        return toRemovalResponse(product);
    }

    private static RemoveProductResponse toRemovalResponse(Product p) {
        return new RemoveProductResponse(
            p.getId(),
            p.getSku(),
            p.getName(),
            !p.isActive(),
            p.getArchivedAt(),
            p.getFirquiSyncStatus(),
            p.getFirquiProductId(),
            p.getFirquiLastError(),
            true
        );
    }

    public record LoadedImageResource(ProductImage metadata, Resource resource) {}

    @Transactional(readOnly = true)
    public LoadedImageResource loadImage(Long imageId) {
        ProductImage img = productImageRepository.findById(imageId)
            .orElseThrow(() -> new ResourceNotFoundException("Product image not found: " + imageId));
        Resource resource = imageStorageService.loadAsResource(img.getStorageKey());
        return new LoadedImageResource(img, resource);
    }

    private Product requireBranchProduct(TenantPrincipal principal, Long productId) {
        return productRepository
            .findByIdAndOrganizationIdAndBranchIdAndActiveTrue(productId, principal.organizationId(), principal.branchId())
            .orElseThrow(() -> new ResourceNotFoundException("Product not found: " + productId));
    }

    private void applyFields(
        Product p,
        UpsertProductRequest req,
        GoldRate rate,
        BigDecimal gross,
        BigDecimal stone,
        Instant now
    ) {
        p.setName(req.name().trim());
        p.setCategory(normalizeOptional(req.category()));
        p.setMetalType(rate.getMetalType());
        p.setPurityCode(rate.getPurityCode());
        p.setGrossWeight(gross);
        p.setStoneWeight(stone);
        p.setNetWeight(gross.subtract(stone).setScale(3, RoundingMode.HALF_UP));
        p.setStoneCharges(req.stoneCharges().setScale(2, RoundingMode.HALF_UP));
        p.setMakingChargePerGram(req.makingChargePerGram().setScale(2, RoundingMode.HALF_UP));
        p.setWastagePercent(req.wastagePercent().setScale(2, RoundingMode.HALF_UP));
        p.setCostPrice(req.costPrice().setScale(2, RoundingMode.HALF_UP));
        p.setAvailableQty(req.availableQty());
        p.setReorderLevel(req.reorderLevel());
        p.setUpdatedAt(now);
    }

    private void recordMovement(
        TenantPrincipal principal,
        Product p,
        String movementType,
        int delta,
        int before,
        int after,
        String notes
    ) {
        InventoryMovement mv = new InventoryMovement();
        mv.setOrganizationId(principal.organizationId());
        mv.setBranchId(principal.branchId());
        mv.setProductId(p.getId());
        mv.setMovementType(movementType);
        mv.setQuantityDelta(delta);
        mv.setQtyBefore(before);
        mv.setQtyAfter(after);
        mv.setReferenceType("PRODUCT");
        mv.setReferenceId(p.getId());
        mv.setNotes(notes);
        mv.setCreatedBy(principal.userId());
        mv.setCreatedAt(Instant.now());
        movementRepository.save(mv);
    }

    private ProductManagementDto toDto(
        Product p,
        List<ProductImage> images,
        Map<String, GoldRate> rates,
        BigDecimal orgGstPct
    ) {
        GoldRate rate = rates.get(p.getPurityCode().toUpperCase(Locale.ROOT));
        BigDecimal goldRate = rate != null ? rate.getRatePerGram() : BigDecimal.ZERO;
        BigDecimal sellingPrice = BigDecimal.ZERO;
        if (rate != null) {
            BigDecimal gstPct = p.getTaxRatePercent() != null ? p.getTaxRatePercent() : orgGstPct;
            LineCalculation calc = calculationService.calculateLine(p, goldRate, BigDecimal.ZERO, gstPct, 1);
            sellingPrice = calc.unitTotal();
        }

        ProductImageDto mainImage = images.stream()
            .filter(i -> i.getImageRole() == ProductImageRole.MAIN)
            .map(ProductImageDto::from)
            .findFirst()
            .orElse(null);

        List<ProductImageDto> referenceImages = images.stream()
            .filter(i -> i.getImageRole() == ProductImageRole.REFERENCE)
            .sorted(Comparator.comparing(ProductImage::getSortOrder))
            .map(ProductImageDto::from)
            .toList();

        return new ProductManagementDto(
            p.getId(),
            p.getSku(),
            p.getName(),
            p.getCategory(),
            p.getMetalType(),
            p.getPurityCode(),
            p.getGrossWeight(),
            p.getStoneWeight(),
            p.getNetWeight(),
            p.getStoneCharges(),
            p.getMakingChargePerGram(),
            p.getWastagePercent(),
            p.getCostPrice(),
            p.getAvailableQty(),
            p.getReorderLevel(),
            goldRate,
            sellingPrice,
            mainImage,
            referenceImages,
            p.getFirquiProductId(),
            p.getFirquiSyncStatus() == null ? FirquiSyncStatus.DRAFT : p.getFirquiSyncStatus(),
            p.getFirquiLastSyncedAt(),
            p.getFirquiLastError(),
            p.getFirquiSyncAttempts() == null ? 0 : p.getFirquiSyncAttempts(),
            p.getCreatedAt(),
            p.getUpdatedAt()
        );
    }

    private static int validateSlot(ProductImageRole role, Integer slot) {
        if (role == ProductImageRole.MAIN) {
            int s = slot == null ? 0 : slot;
            if (s != 0) {
                throw new BusinessException(HttpStatus.BAD_REQUEST, "INVALID_IMAGE_SLOT",
                    "Main product image must use slot 0.");
            }
            return 0;
        }
        if (slot == null || slot < 1 || slot > 4) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "INVALID_IMAGE_SLOT",
                "Reference image slot must be between 1 and 4.");
        }
        return slot;
    }

    private static void validateWeights(BigDecimal gross, BigDecimal stone) {
        if (stone.compareTo(gross) > 0) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "INVALID_WEIGHT",
                "Stone weight cannot exceed gross weight.");
        }
    }

    private static String normalizeSku(String raw) {
        if (raw == null || raw.isBlank()) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "INVALID_SKU", "SKU is required.");
        }
        return raw.trim().toUpperCase(Locale.ROOT).replaceAll("\\s+", "-");
    }

    private static String normalizeOptional(String s) {
        if (s == null) return null;
        String t = s.trim();
        return t.isEmpty() ? null : t;
    }
}
