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
import com.Genexa.JewelleryOS_backend.products.ProductManagementDtos.CatalogOptionsDto;
import com.Genexa.JewelleryOS_backend.products.ProductManagementDtos.ProductImageDto;
import com.Genexa.JewelleryOS_backend.products.ProductManagementDtos.ProductManagementDto;
import com.Genexa.JewelleryOS_backend.products.ProductManagementDtos.ReceiveStockRequest;
import com.Genexa.JewelleryOS_backend.products.ProductManagementDtos.RemoveProductResponse;
import com.Genexa.JewelleryOS_backend.products.ProductManagementDtos.SkuValidationResponse;
import com.Genexa.JewelleryOS_backend.products.ProductManagementDtos.UpsertProductRequest;
import com.Genexa.JewelleryOS_backend.sales.BillingCalculationService;
import com.Genexa.JewelleryOS_backend.sales.BillingCalculationService.LineCalculation;
import com.Genexa.JewelleryOS_backend.security.TenantPrincipal;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import org.springframework.core.io.Resource;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

@Service
public class ProductService {

    private static final Pattern SKU_PATTERN = Pattern.compile("^[A-Z0-9][A-Z0-9_-]{1,59}$");
    private static final Pattern JW_SKU_PATTERN = Pattern.compile("^JW-(\\d+)$", Pattern.CASE_INSENSITIVE);
    private static final BigDecimal MAX_SELLING_PRICE = new BigDecimal("10000000.00");
    private static final List<String> DEFAULT_FIRQUI_CATEGORIES = List.of(
        "Bracelets & Cuffs",
        "Earrings",
        "Necklaces",
        "Rings",
        "Brooches"
    );
    private static final List<String> DEFAULT_FIRQUI_COLLECTIONS = List.of(
        "Pearls Gone Rogue"
    );

    private final ProductRepository productRepository;
    private final ProductImageRepository productImageRepository;
    private final ProductImageStorageService imageStorageService;
    private final GoldRateService goldRateService;
    private final OrganizationRepository organizationRepository;
    private final BillingCalculationService calculationService;
    private final InventoryMovementRepository movementRepository;

    @PersistenceContext
    private EntityManager entityManager;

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
        return listProducts(principal, query, null);
    }

    @Transactional(readOnly = true)
    public List<ProductManagementDto> listProducts(TenantPrincipal principal, String query, String statusFilter) {
        String q = query == null ? "" : query.trim();
        String sf = statusFilter == null ? "" : statusFilter.trim().toUpperCase(Locale.ROOT);

        List<Product> products;
        if (sf.isEmpty() || sf.equals("ACTIVE")) {
            products = q.isEmpty()
                ? productRepository.findByOrganizationIdAndBranchIdAndActiveTrueOrderBySkuAsc(principal.organizationId(), principal.branchId())
                : productRepository.search(principal.organizationId(), principal.branchId(), q);
        } else if (sf.equals("ALL")) {
            products = q.isEmpty()
                ? productRepository.findByOrganizationIdAndBranchIdOrderBySkuAsc(principal.organizationId(), principal.branchId())
                : productRepository.searchAnyState(principal.organizationId(), principal.branchId(), null, q);
        } else {
            ProductStatus targetStatus = parseStatus(sf);
            products = q.isEmpty()
                ? productRepository.findByOrganizationIdAndBranchIdAndStatusOrderBySkuAsc(principal.organizationId(), principal.branchId(), targetStatus)
                : productRepository.searchAnyState(principal.organizationId(), principal.branchId(), targetStatus, q);
        }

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
        Product product = requireBranchProductAnyState(principal, productId);
        return mapToManagementDto(principal, product);
    }

    @Transactional(readOnly = true)
    public ProductManagementDto getProductAnyState(TenantPrincipal principal, Long productId) {
        return getProduct(principal, productId);
    }

    @Transactional(readOnly = true)
    public String generateNextSku(TenantPrincipal principal) {
        return generateNextUniqueSku(principal.organizationId());
    }

    @Transactional(readOnly = true)
    public SkuValidationResponse validateSku(TenantPrincipal principal, String rawSku, Long excludeProductId) {
        if (rawSku == null || rawSku.isBlank()) {
            return new SkuValidationResponse("", false, false, "SKU is required.");
        }
        String sku = rawSku.trim().toUpperCase(Locale.ROOT).replaceAll("\\s+", "-");
        if (!SKU_PATTERN.matcher(sku).matches()) {
            return new SkuValidationResponse(sku, false, false,
                "SKU must be 2–60 characters using letters, numbers, '-' or '_' (e.g. JW-008).");
        }
        Optional<Product> existing = productRepository
            .findByOrganizationIdAndSkuIgnoreCaseAndActiveTrue(principal.organizationId(), sku);
        boolean available = existing.isEmpty() || (excludeProductId != null && existing.get().getId().equals(excludeProductId));
        if (!available) {
            return new SkuValidationResponse(sku, true, false, "SKU " + sku + " is already in use.");
        }
        return new SkuValidationResponse(sku, true, true, "SKU " + sku + " is valid and available.");
    }

    @Transactional(readOnly = true)
    public CatalogOptionsDto getCatalogOptions(TenantPrincipal principal) {
        LinkedHashMap<String, String> categories = new LinkedHashMap<>();
        for (String c : DEFAULT_FIRQUI_CATEGORIES) {
            categories.put(c.toLowerCase(Locale.ROOT), c);
        }
        for (String c : productRepository.findDistinctCategories(principal.organizationId())) {
            String trimmed = c == null ? "" : c.trim();
            if (!trimmed.isEmpty()) {
                categories.putIfAbsent(trimmed.toLowerCase(Locale.ROOT), trimmed);
            }
        }

        LinkedHashMap<String, String> collections = new LinkedHashMap<>();
        for (String c : DEFAULT_FIRQUI_COLLECTIONS) {
            collections.put(c.toLowerCase(Locale.ROOT), c);
        }
        for (String c : productRepository.findDistinctCollections(principal.organizationId())) {
            String trimmed = c == null ? "" : c.trim();
            if (!trimmed.isEmpty()) {
                collections.putIfAbsent(trimmed.toLowerCase(Locale.ROOT), trimmed);
            }
        }

        return new CatalogOptionsDto(
            categories.values().stream().sorted(String.CASE_INSENSITIVE_ORDER).toList(),
            collections.values().stream().sorted(String.CASE_INSENSITIVE_ORDER).toList()
        );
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
        String sku = (req.sku() == null || req.sku().isBlank())
            ? generateNextUniqueSku(principal.organizationId())
            : normalizeSku(req.sku());

        if (productRepository.findByOrganizationIdAndSkuIgnoreCaseAndActiveTrue(principal.organizationId(), sku).isPresent()) {
            throw new BusinessException(HttpStatus.CONFLICT, "DUPLICATE_SKU", "SKU " + sku + " already exists.");
        }

        GoldRate rate = goldRateService.requireCurrentRate(principal.organizationId(), req.purityCode().trim());
        BigDecimal gross = req.grossWeight().setScale(3, RoundingMode.HALF_UP);
        BigDecimal stone = req.stoneWeight().setScale(3, RoundingMode.HALF_UP);
        validateWeights(gross, stone);

        ProductStatus targetStatus = req.status() != null ? req.status() : ProductStatus.PUBLISHED;
        Instant now = Instant.now();
        Product p = new Product();
        p.setOrganizationId(principal.organizationId());
        p.setBranchId(principal.branchId());
        p.setSku(sku);
        applyFields(p, req, rate, gross, stone, targetStatus, now);
        p.setFirquiSyncStatus(FirquiSyncStatus.DRAFT);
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
        Product p = requireBranchProductAnyState(principal, productId);

        // Keep existing SKU when editing; if an explicit SKU is passed, validate it matches or is unique
        String sku = (req.sku() == null || req.sku().isBlank()) ? p.getSku() : normalizeSku(req.sku());
        if (!sku.equalsIgnoreCase(p.getSku())) {
            Optional<Product> existingBySku = productRepository
                .findByOrganizationIdAndSkuIgnoreCaseAndActiveTrue(principal.organizationId(), sku);
            if (existingBySku.isPresent() && !existingBySku.get().getId().equals(productId)) {
                throw new BusinessException(HttpStatus.CONFLICT, "DUPLICATE_SKU", "SKU " + sku + " already exists.");
            }
            p.setSku(sku);
        }

        GoldRate rate = goldRateService.requireCurrentRate(principal.organizationId(), req.purityCode().trim());
        BigDecimal gross = req.grossWeight().setScale(3, RoundingMode.HALF_UP);
        BigDecimal stone = req.stoneWeight().setScale(3, RoundingMode.HALF_UP);
        validateWeights(gross, stone);

        ProductStatus targetStatus = req.status() != null
            ? req.status()
            : (p.getStatus() != null ? p.getStatus() : (p.isActive() ? ProductStatus.PUBLISHED : ProductStatus.ARCHIVED));

        int qtyBefore = p.getAvailableQty();
        int qtyAfter = req.availableQty();
        Instant now = Instant.now();

        applyFields(p, req, rate, gross, stone, targetStatus, now);

        boolean hasMain = productImageRepository.existsByProductIdAndImageRole(p.getId(), ProductImageRole.MAIN);
        if (targetStatus == ProductStatus.PUBLISHED) {
            p.setFirquiSyncStatus(hasMain ? FirquiSyncStatus.PENDING : FirquiSyncStatus.DRAFT);
        } else if (targetStatus == ProductStatus.DRAFT) {
            p.setFirquiSyncStatus(FirquiSyncStatus.DRAFT);
        }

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
    public ProductManagementDto changeStatus(TenantPrincipal principal, Long productId, ProductStatus targetStatus) {
        if (targetStatus == null) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "INVALID_STATUS", "Status must be DRAFT, PUBLISHED, or ARCHIVED.");
        }
        Product p = productRepository
            .findByIdAnyStateForUpdate(principal.organizationId(), principal.branchId(), productId)
            .orElseThrow(() -> new ResourceNotFoundException("Product not found: " + productId));

        Instant now = Instant.now();
        if (targetStatus != ProductStatus.ARCHIVED && !p.isActive()) {
            // Restoring an archived product: verify its SKU is not already taken by an active product
            Optional<Product> conflict = productRepository
                .findByOrganizationIdAndSkuIgnoreCaseAndActiveTrue(principal.organizationId(), p.getSku());
            if (conflict.isPresent() && !conflict.get().getId().equals(p.getId())) {
                throw new BusinessException(HttpStatus.CONFLICT, "DUPLICATE_SKU",
                    "Cannot restore SKU " + p.getSku() + " because another active product uses it.");
            }
        }

        if (targetStatus == ProductStatus.PUBLISHED) {
            if (!productImageRepository.existsByProductIdAndImageRole(productId, ProductImageRole.MAIN)) {
                throw new BusinessException(HttpStatus.BAD_REQUEST, "MAIN_IMAGE_REQUIRED",
                    "Main product image is required before publishing.");
            }
            validatePublishFields(p);
            p.setActive(true);
            p.setArchivedAt(null);
            p.setStatus(ProductStatus.PUBLISHED);
            p.setFirquiSyncStatus(FirquiSyncStatus.PENDING);
            p.setFirquiLastError(null);
        } else if (targetStatus == ProductStatus.DRAFT) {
            p.setActive(true);
            p.setArchivedAt(null);
            p.setStatus(ProductStatus.DRAFT);
            p.setFirquiSyncStatus(FirquiSyncStatus.DRAFT);
            p.setFirquiLastError("Product is saved as a draft. Publish it to sync with Firqui Jewels.");
        } else {
            boolean needsRemoteRemoval = p.getFirquiProductId() != null
                || p.getFirquiSyncStatus() == FirquiSyncStatus.SYNCED
                || p.getFirquiSyncStatus() == FirquiSyncStatus.PENDING
                || p.getFirquiSyncStatus() == FirquiSyncStatus.FAILED;
            p.setActive(false);
            p.setArchivedAt(now);
            p.setStatus(ProductStatus.ARCHIVED);
            if (needsRemoteRemoval) {
                p.setFirquiSyncStatus(FirquiSyncStatus.PENDING_REMOVAL);
            } else {
                p.setFirquiSyncStatus(FirquiSyncStatus.REMOVED);
                p.setFirquiLastError(null);
            }
        }

        p.setUpdatedAt(now);
        productRepository.saveAndFlush(p);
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
        if (after > 0 && "Out of Stock".equals(p.getAvailability())) {
            p.setAvailability("In Stock");
        }
        p.setUpdatedAt(Instant.now());
        if (p.getStatus() == ProductStatus.PUBLISHED
            && productImageRepository.existsByProductIdAndImageRole(p.getId(), ProductImageRole.MAIN)) {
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
        Product product = requireBranchProductAnyState(principal, productId);
        int sortOrder = validateSlot(productId, role, slot);

        boolean isVideoRole = role == ProductImageRole.VIDEO;
        StoredImageFile stored = imageStorageService.store(principal.organizationId(), productId, file, isVideoRole);
        boolean savedToDb = false;
        String oldStorageKeyToDelete = null;
        try {
            Optional<ProductImage> dupChecksum = productImageRepository
                .findByProductIdAndSha256Checksum(productId, stored.sha256Checksum());
            if (dupChecksum.isPresent() && !dupChecksum.get().getSortOrder().equals(sortOrder)) {
                throw new BusinessException(HttpStatus.CONFLICT, "DUPLICATE_IMAGE",
                    "This media file has already been uploaded to another slot for this product.");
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
            entity.setMediaType(stored.mediaType());
            entity.setFileSizeBytes(stored.sizeBytes());
            entity.setSha256Checksum(stored.sha256Checksum());
            if (entity.getCreatedAt() == null) {
                entity.setCreatedAt(now);
            }
            entity.setUpdatedAt(now);

            ProductImage saved = productImageRepository.saveAndFlush(entity);
            savedToDb = true;

            if (product.getStatus() == ProductStatus.PUBLISHED
                && productImageRepository.existsByProductIdAndImageRole(productId, ProductImageRole.MAIN)) {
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
        Product product = requireBranchProductAnyState(principal, productId);
        ProductImage image = productImageRepository
            .findByIdAndOrganizationIdAndProductId(imageId, principal.organizationId(), productId)
            .orElseThrow(() -> new ResourceNotFoundException("Product media not found: " + imageId));

        String storageKey = image.getStorageKey();
        productImageRepository.delete(image);
        productImageRepository.flush();

        boolean hasMain = productImageRepository.existsByProductIdAndImageRole(productId, ProductImageRole.MAIN);
        if (product.getStatus() == ProductStatus.PUBLISHED) {
            product.setFirquiSyncStatus(hasMain ? FirquiSyncStatus.PENDING : FirquiSyncStatus.DRAFT);
            if (!hasMain) {
                product.setFirquiLastError("Main product image is required before publishing to Firqui Jewels.");
            }
        }
        product.setUpdatedAt(Instant.now());
        productRepository.save(product);

        imageStorageService.deleteQuietly(storageKey);
    }

    @Transactional
    public ProductManagementDto reorderMedia(TenantPrincipal principal, Long productId, List<Long> orderedMediaIds) {
        Product product = requireBranchProductAnyState(principal, productId);
        List<ProductImage> all = productImageRepository
            .findByOrganizationIdAndProductIdOrderBySortOrderAsc(principal.organizationId(), productId);
        if (all.isEmpty() || orderedMediaIds == null || orderedMediaIds.isEmpty()) {
            return getProduct(principal, productId);
        }

        Map<Long, ProductImage> byId = all.stream().collect(Collectors.toMap(ProductImage::getId, i -> i));
        List<ProductImage> orderedImages = new ArrayList<>();
        List<ProductImage> orderedVideos = new ArrayList<>();
        Set<Long> seen = new HashSet<>();

        for (Long id : orderedMediaIds) {
            ProductImage item = byId.get(id);
            if (item == null || !seen.add(id)) continue;
            if (item.getImageRole() == ProductImageRole.VIDEO) {
                orderedVideos.add(item);
            } else {
                orderedImages.add(item);
            }
        }
        for (ProductImage item : all) {
            if (!seen.contains(item.getId())) {
                if (item.getImageRole() == ProductImageRole.VIDEO) {
                    orderedVideos.add(item);
                } else {
                    orderedImages.add(item);
                }
            }
        }

        if (orderedImages.size() > 5) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "INVALID_MEDIA_ORDER",
                "At most 1 main image and 4 reference images can be ordered.");
        }

        Instant now = Instant.now();
        // Phase 1: shift all sort_order values above 1000 to avoid unique constraint collisions
        int temp = 1000;
        for (ProductImage img : all) {
            img.setSortOrder(temp++);
            img.setImageRole(ProductImageRole.REFERENCE);
            img.setUpdatedAt(now);
        }
        productImageRepository.saveAllAndFlush(all);

        // Phase 2: assign canonical slots: 0=MAIN, 1..4=REFERENCE, 5+=VIDEO
        for (int i = 0; i < orderedImages.size(); i++) {
            ProductImage img = orderedImages.get(i);
            img.setSortOrder(i);
            img.setImageRole(i == 0 ? ProductImageRole.MAIN : ProductImageRole.REFERENCE);
            img.setUpdatedAt(now);
        }
        for (int i = 0; i < orderedVideos.size(); i++) {
            ProductImage vid = orderedVideos.get(i);
            vid.setSortOrder(5 + i);
            vid.setImageRole(ProductImageRole.VIDEO);
            vid.setUpdatedAt(now);
        }
        productImageRepository.saveAllAndFlush(all);

        if (product.getStatus() == ProductStatus.PUBLISHED
            && productImageRepository.existsByProductIdAndImageRole(productId, ProductImageRole.MAIN)) {
            product.setFirquiSyncStatus(FirquiSyncStatus.PENDING);
            product.setUpdatedAt(now);
            productRepository.save(product);
        }

        return getProduct(principal, productId);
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
        product.setStatus(ProductStatus.ARCHIVED);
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

    @Transactional
    public Map<String, Object> deleteProductPermanently(TenantPrincipal principal, Long productId) {
        Product product = productRepository
            .findByIdAnyStateForUpdate(principal.organizationId(), principal.branchId(), productId)
            .orElseThrow(() -> new ResourceNotFoundException("Product not found: " + productId));

        Number invoiceCount = (Number) entityManager
            .createNativeQuery("SELECT COUNT(*) FROM invoice_items WHERE product_id = ?1")
            .setParameter(1, productId)
            .getSingleResult();
        Number purchaseCount = (Number) entityManager
            .createNativeQuery("SELECT COUNT(*) FROM purchases WHERE product_id = ?1")
            .setParameter(1, productId)
            .getSingleResult();

        if ((invoiceCount != null && invoiceCount.longValue() > 0)
            || (purchaseCount != null && purchaseCount.longValue() > 0)) {
            throw new BusinessException(HttpStatus.CONFLICT, "PRODUCT_HAS_HISTORY",
                "This product has historical invoices or supplier purchases and cannot be permanently deleted. Archive it instead to preserve records.");
        }

        List<String> storageKeys = productImageRepository
            .findByOrganizationIdAndProductIdOrderBySortOrderAsc(principal.organizationId(), productId)
            .stream()
            .map(ProductImage::getStorageKey)
            .toList();

        String sku = product.getSku();
        String name = product.getName();

        entityManager.createNativeQuery("DELETE FROM inventory_movements WHERE product_id = ?1")
            .setParameter(1, productId)
            .executeUpdate();
        productRepository.delete(product);
        productRepository.flush();

        storageKeys.forEach(imageStorageService::deleteQuietly);

        return Map.of(
            "deleted", true,
            "id", productId,
            "sku", sku,
            "name", name
        );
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

    private Product requireBranchProductAnyState(TenantPrincipal principal, Long productId) {
        return productRepository
            .findByIdAndOrganizationIdAndBranchId(productId, principal.organizationId(), principal.branchId())
            .orElseThrow(() -> new ResourceNotFoundException("Product not found: " + productId));
    }

    private void applyFields(
        Product p,
        UpsertProductRequest req,
        GoldRate rate,
        BigDecimal gross,
        BigDecimal stone,
        ProductStatus targetStatus,
        Instant now
    ) {
        String cleanName = ProductRichTextSanitizer.plainText(req.name());
        if (cleanName == null || cleanName.length() < 2) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "INVALID_NAME",
                "Please enter a product title (at least 2 characters).");
        }
        p.setName(cleanName);
        p.setCategory(normalizeOptional(req.category()));
        p.setCollection(normalizeOptional(req.collection()));
        p.setDescription(limitLength(ProductRichTextSanitizer.richText(req.description()), 20_000, "Description"));
        p.setMaterial(limitLength(ProductRichTextSanitizer.plainText(req.material()), 200, "Material"));
        p.setGemstone(limitLength(ProductRichTextSanitizer.plainText(req.gemstone()), 200, "Gemstone"));
        p.setMeasurementsJson(ProductRichTextSanitizer.toJsonArray(cleanList(req.measurement(), 100, "Each size")));
        p.setColor(limitLength(ProductRichTextSanitizer.plainText(req.color()), 200, "Color"));
        p.setProductDetailsDescription(limitLength(
            ProductRichTextSanitizer.richText(req.productDetailsDescription()), 20_000, "Product details"));
        p.setHighlightsJson(ProductRichTextSanitizer.toJsonArray(cleanList(req.productDetailsHighlights(), 300, "Each highlight")));
        p.setTags(limitLength(ProductRichTextSanitizer.plainText(req.tags()), 500, "Tags"));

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

        BigDecimal selling = req.sellingPrice() != null ? req.sellingPrice().setScale(2, RoundingMode.HALF_UP) : null;
        if (selling != null && selling.compareTo(MAX_SELLING_PRICE) > 0) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "INVALID_PRICE", "Selling price looks too high.");
        }
        p.setSellingPrice(selling);

        BigDecimal compare = req.comparePrice() != null ? req.comparePrice().setScale(2, RoundingMode.HALF_UP) : null;
        if (compare != null && compare.compareTo(BigDecimal.ZERO) <= 0) {
            compare = null;
        }
        p.setComparePrice(compare);

        String avail = normalizeAvailability(req.availability(), req.availableQty(), targetStatus == ProductStatus.PUBLISHED);
        p.setAvailability(avail);
        if ("Arriving Soon".equals(avail)) {
            String date = req.restockDate() != null ? req.restockDate().trim() : "";
            if (targetStatus == ProductStatus.PUBLISHED) {
                validateFutureDate(date);
            } else if (!date.isEmpty()) {
                try {
                    LocalDate.parse(date);
                } catch (DateTimeParseException ex) {
                    date = "";
                }
            }
            p.setRestockDate(date.isEmpty() ? null : date);
        } else {
            p.setRestockDate(null);
        }

        p.setStatus(targetStatus);
        if (targetStatus == ProductStatus.ARCHIVED) {
            p.setActive(false);
            if (p.getArchivedAt() == null) {
                p.setArchivedAt(now);
            }
        } else {
            p.setActive(true);
            p.setArchivedAt(null);
        }

        if (targetStatus == ProductStatus.PUBLISHED) {
            validatePublishFields(p);
        }

        p.setUpdatedAt(now);
    }

    private void validatePublishFields(Product p) {
        if (p.getSellingPrice() != null) {
            if (p.getSellingPrice().compareTo(BigDecimal.ZERO) <= 0) {
                throw new BusinessException(HttpStatus.BAD_REQUEST, "INVALID_PRICE",
                    "Selling price must be greater than ₹0 to publish.");
            }
            if (p.getComparePrice() != null && p.getComparePrice().compareTo(p.getSellingPrice()) <= 0) {
                throw new BusinessException(HttpStatus.BAD_REQUEST, "INVALID_COMPARE_PRICE",
                    "Compare-at price must be higher than the selling price, or left empty.");
            }
        }
        if ("In Stock".equals(p.getAvailability()) && p.getAvailableQty() < 1) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "INVALID_AVAILABILITY",
                "An \"In Stock\" product needs a stock quantity of at least 1, or choose \"Out of Stock\" / \"Arriving Soon\".");
        }
        if ("Arriving Soon".equals(p.getAvailability())) {
            validateFutureDate(p.getRestockDate());
        }
    }

    private static void validateFutureDate(String rawDate) {
        String d = rawDate == null ? "" : rawDate.trim();
        if (d.isEmpty()) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "RESTOCK_DATE_REQUIRED",
                "Please set the expected restock date for an \"Arriving Soon\" product.");
        }
        try {
            LocalDate parsed = LocalDate.parse(d);
            if (parsed.isBefore(LocalDate.now())) {
                throw new BusinessException(HttpStatus.BAD_REQUEST, "RESTOCK_DATE_PAST",
                    "Restock date is in the past. Please choose today or a future date.");
            }
        } catch (DateTimeParseException ex) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "INVALID_RESTOCK_DATE",
                "Restock date must be a valid date (YYYY-MM-DD).");
        }
    }

    private String generateNextUniqueSku(Long organizationId) {
        List<String> existingSkus = productRepository.findAllSkusByOrganizationId(organizationId);
        int maxNum = 0;
        for (String existing : existingSkus) {
            if (existing == null) continue;
            Matcher m = JW_SKU_PATTERN.matcher(existing.trim());
            if (m.matches()) {
                try {
                    int n = Integer.parseInt(m.group(1));
                    if (n > maxNum) maxNum = n;
                } catch (NumberFormatException ignored) {
                }
            }
        }
        int nextNum = Math.max(maxNum + 1, existingSkus.size() + 1);
        String candidate = formatJwSku(nextNum);
        while (productRepository.existsByOrganizationIdAndSkuIgnoreCase(organizationId, candidate)) {
            nextNum++;
            candidate = formatJwSku(nextNum);
        }
        return candidate;
    }

    private static String formatJwSku(int number) {
        return String.format(Locale.ROOT, "JW-%03d", number);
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
        BigDecimal calculatedSellingPrice = BigDecimal.ZERO;
        if (rate != null) {
            BigDecimal gstPct = p.getTaxRatePercent() != null ? p.getTaxRatePercent() : orgGstPct;
            LineCalculation calc = calculationService.calculateLine(p, goldRate, BigDecimal.ZERO, gstPct, 1);
            calculatedSellingPrice = calc.unitTotal();
        }
        BigDecimal effectiveSellingPrice = p.getSellingPrice() != null ? p.getSellingPrice() : calculatedSellingPrice;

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

        List<ProductImageDto> videos = images.stream()
            .filter(i -> i.getImageRole() == ProductImageRole.VIDEO)
            .sorted(Comparator.comparing(ProductImage::getSortOrder))
            .map(ProductImageDto::from)
            .toList();

        ProductStatus status = p.getStatus() != null
            ? p.getStatus()
            : (p.isActive() ? ProductStatus.PUBLISHED : ProductStatus.ARCHIVED);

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
            effectiveSellingPrice,
            mainImage,
            referenceImages,
            p.getFirquiProductId(),
            p.getFirquiSyncStatus() == null ? FirquiSyncStatus.DRAFT : p.getFirquiSyncStatus(),
            p.getFirquiLastSyncedAt(),
            p.getFirquiLastError(),
            p.getFirquiSyncAttempts() == null ? 0 : p.getFirquiSyncAttempts(),
            p.getCreatedAt(),
            p.getUpdatedAt(),
            p.getCollection(),
            p.getDescription(),
            p.getMaterial(),
            p.getGemstone(),
            ProductRichTextSanitizer.fromJsonArray(p.getMeasurementsJson()),
            p.getColor(),
            p.getProductDetailsDescription(),
            ProductRichTextSanitizer.fromJsonArray(p.getHighlightsJson()),
            p.getComparePrice(),
            calculatedSellingPrice,
            p.getAvailability() != null ? p.getAvailability() : "In Stock",
            p.getRestockDate(),
            p.getTags(),
            status,
            p.isActive(),
            p.getArchivedAt(),
            videos
        );
    }

    private int validateSlot(Long productId, ProductImageRole role, Integer slot) {
        if (role == ProductImageRole.MAIN) {
            int s = slot == null ? 0 : slot;
            if (s != 0) {
                throw new BusinessException(HttpStatus.BAD_REQUEST, "INVALID_IMAGE_SLOT",
                    "Main product image must use slot 0.");
            }
            return 0;
        }
        if (role == ProductImageRole.REFERENCE) {
            if (slot == null || slot < 1 || slot > 4) {
                throw new BusinessException(HttpStatus.BAD_REQUEST, "INVALID_IMAGE_SLOT",
                    "Reference image slot must be between 1 and 4.");
            }
            return slot;
        }
        if (role == ProductImageRole.VIDEO) {
            if (slot != null) {
                if (slot < 5) {
                    throw new BusinessException(HttpStatus.BAD_REQUEST, "INVALID_VIDEO_SLOT",
                        "Video slots must use sort order 5 or higher.");
                }
                return slot;
            }
            int maxSlot = productImageRepository.findMaxSortOrderByProductId(productId);
            return Math.max(5, maxSlot + 1);
        }
        throw new BusinessException(HttpStatus.BAD_REQUEST, "INVALID_MEDIA_ROLE", "Unsupported media role.");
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
        String sku = raw.trim().toUpperCase(Locale.ROOT).replaceAll("\\s+", "-");
        if (!SKU_PATTERN.matcher(sku).matches()) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "INVALID_SKU",
                "SKU must be 2–60 characters using letters, numbers, '-' or '_' (e.g. JW-008).");
        }
        return sku;
    }

    private static String normalizeAvailability(String raw, int stock, boolean strict) {
        if (raw == null || raw.isBlank()) {
            return stock > 0 ? "In Stock" : (strict ? "In Stock" : "Out of Stock");
        }
        String v = raw.trim().toLowerCase(Locale.ROOT);
        if (v.equals("in stock") || v.equals("in_stock") || v.equals("instock")) return "In Stock";
        if (v.startsWith("arriving") || v.contains("pre-order") || v.contains("preorder")) return "Arriving Soon";
        if (v.equals("out of stock") || v.equals("out_of_stock") || v.equals("outofstock")) return "Out of Stock";
        throw new BusinessException(HttpStatus.BAD_REQUEST, "INVALID_AVAILABILITY",
            "Availability must be \"In Stock\", \"Arriving Soon\", or \"Out of Stock\".");
    }

    private static ProductStatus parseStatus(String raw) {
        try {
            return ProductStatus.valueOf(raw.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException ex) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "INVALID_STATUS",
                "Status must be DRAFT, PUBLISHED, or ARCHIVED.");
        }
    }

    private static String limitLength(String value, int max, String label) {
        if (value != null && value.length() > max) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "FIELD_TOO_LONG",
                label + " must be at most " + max + " characters.");
        }
        return value;
    }

    private static List<String> cleanList(List<String> values, int maxEach, String label) {
        List<String> out = new ArrayList<>();
        if (values == null) return out;
        for (String v : values) {
            String t = ProductRichTextSanitizer.plainText(v);
            if (t != null) {
                out.add(limitLength(t, maxEach, label));
            }
        }
        return out;
    }

    private static String normalizeOptional(String s) {
        if (s == null) return null;
        String t = s.trim();
        return t.isEmpty() ? null : t;
    }
}
