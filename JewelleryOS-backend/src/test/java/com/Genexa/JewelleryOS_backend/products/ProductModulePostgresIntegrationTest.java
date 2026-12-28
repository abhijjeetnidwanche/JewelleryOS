package com.Genexa.JewelleryOS_backend.products;

import static org.junit.jupiter.api.Assertions.*;

import com.Genexa.JewelleryOS_backend.common.BusinessException;
import com.Genexa.JewelleryOS_backend.goldrates.GoldRateService;
import com.Genexa.JewelleryOS_backend.inventory.InventoryMovementRepository;
import com.Genexa.JewelleryOS_backend.inventory.InventoryService;
import com.Genexa.JewelleryOS_backend.invoices.InvoiceDtos.InvoiceDto;
import com.Genexa.JewelleryOS_backend.invoices.InvoiceService;
import com.Genexa.JewelleryOS_backend.organization.OrganizationRepository;
import com.Genexa.JewelleryOS_backend.products.FirquiProductSyncClient.FirquiProductRemovalPayload;
import com.Genexa.JewelleryOS_backend.products.FirquiProductSyncClient.FirquiProductSyncPayload;
import com.Genexa.JewelleryOS_backend.products.FirquiProductSyncClient.FirquiSyncResult;
import com.Genexa.JewelleryOS_backend.products.ProductManagementDtos.ProductImageDto;
import com.Genexa.JewelleryOS_backend.products.ProductManagementDtos.ProductManagementDto;
import com.Genexa.JewelleryOS_backend.products.ProductManagementDtos.ReceiveStockRequest;
import com.Genexa.JewelleryOS_backend.products.ProductManagementDtos.RemoveProductResponse;
import com.Genexa.JewelleryOS_backend.products.ProductManagementDtos.UpsertProductRequest;
import com.Genexa.JewelleryOS_backend.sales.BillingCalculationService;
import com.Genexa.JewelleryOS_backend.sales.SaleDtos.CreateSaleRequest;
import com.Genexa.JewelleryOS_backend.sales.SaleDtos.SaleLineRequest;
import com.Genexa.JewelleryOS_backend.sales.SaleDtos.SaleResponse;
import com.Genexa.JewelleryOS_backend.sales.SaleService;
import com.Genexa.JewelleryOS_backend.security.TenantPrincipal;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.core.io.Resource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockMultipartFile;

@SpringBootTest(properties = "app.storage.product-images-dir=${java.io.tmpdir}/jewelleryos-it-product-images")
class ProductModulePostgresIntegrationTest {

    @Autowired private ProductService productService;
    @Autowired private ProductRepository productRepository;
    @Autowired private ProductImageRepository productImageRepository;
    @Autowired private ProductImageStorageService imageStorageService;
    @Autowired private OrganizationRepository organizationRepository;
    @Autowired private GoldRateService goldRateService;
    @Autowired private BillingCalculationService calculationService;
    @Autowired private InventoryMovementRepository movementRepository;
    @Autowired private InventoryService inventoryService;
    @Autowired private SaleService saleService;
    @Autowired private InvoiceService invoiceService;
    @Autowired private JdbcTemplate jdbcTemplate;

    private final TenantPrincipal principal = new TenantPrincipal(1L, "admin", "Showroom Admin", 1L, 1L, "ADMIN");

    @Test
    void fullProductAndImageLifecyclePersistsInPostgresAndSupportsOrderedReplacementRemovalAndFirquiRetry() throws Exception {
        String sku = "IT-PROD-" + System.nanoTime();
        Long createdProductId = null;
        List<String> createdStorageKeys = new ArrayList<>();

        try {
            // 1. Create product
            ProductManagementDto created = productService.createProduct(principal, new UpsertProductRequest(
                sku, "Kundan Necklace", "Necklace", "22K",
                new BigDecimal("24.500"), new BigDecimal("2.500"), new BigDecimal("18000.00"),
                new BigDecimal("550.00"), new BigDecimal("3.00"), new BigDecimal("160000.00"),
                3, 1
            ));
            createdProductId = created.id();
            assertNotNull(createdProductId);
            assertEquals("GOLD", created.metalType());
            assertEquals(new BigDecimal("22.000"), created.netWeight());
            assertEquals(FirquiSyncStatus.DRAFT, created.firquiSyncStatus());

            // Reject duplicate SKU
            assertThrows(BusinessException.class, () -> productService.createProduct(principal, new UpsertProductRequest(
                sku, "Duplicate Necklace", "Necklace", "22K",
                new BigDecimal("10.000"), BigDecimal.ZERO, BigDecimal.ZERO,
                new BigDecimal("400.00"), new BigDecimal("2.00"), new BigDecimal("70000.00"),
                1, 1
            )));

            // Reject invalid non-image payload disguised as JPEG
            MockMultipartFile badFile = new MockMultipartFile("file", "fake.jpg", "image/jpeg",
                "not-a-real-image".getBytes(StandardCharsets.UTF_8));
            assertThrows(BusinessException.class, () ->
                productService.uploadImage(principal, created.id(), ProductImageRole.MAIN, 0, badFile)
            );

            // 2. Upload Main image + all 4 Reference images
            MockMultipartFile mainImg = pngFile("main.png", (byte) 1);
            ProductImageDto mainDto = productService.uploadImage(principal, createdProductId, ProductImageRole.MAIN, 0, mainImg);
            assertEquals(ProductImageRole.MAIN, mainDto.role());
            assertEquals(0, mainDto.sortOrder());

            // Duplicate image checksum on another slot must be rejected
            MockMultipartFile duplicateImg = pngFile("dup.png", (byte) 1);
            Long finalProdId = createdProductId;
            BusinessException dupEx = assertThrows(BusinessException.class, () ->
                productService.uploadImage(principal, finalProdId, ProductImageRole.REFERENCE, 1, duplicateImg)
            );
            assertEquals("DUPLICATE_IMAGE", dupEx.getCode());

            for (int slot = 1; slot <= 4; slot++) {
                ProductImageDto refDto = productService.uploadImage(
                    principal, createdProductId, ProductImageRole.REFERENCE, slot, pngFile("ref" + slot + ".png", (byte) (slot + 10))
                );
                assertEquals(ProductImageRole.REFERENCE, refDto.role());
                assertEquals(slot, refDto.sortOrder());
            }

            ProductManagementDto loaded = productService.getProduct(principal, createdProductId);
            assertNotNull(loaded.mainImage());
            assertEquals(4, loaded.referenceImages().size());
            assertEquals(List.of(1, 2, 3, 4), loaded.referenceImages().stream().map(ProductImageDto::sortOrder).toList());

            // Verify binary resource readable from persistent storage
            Resource res = productService.loadImage(loaded.mainImage().id()).resource();
            assertTrue(res.exists() && res.isReadable());

            // 3. Replace Main image & Replace Reference image 2
            ProductImageDto replacedMain = productService.uploadImage(
                principal, createdProductId, ProductImageRole.MAIN, 0, pngFile("main-v2.png", (byte) 55)
            );
            assertEquals(mainDto.id(), replacedMain.id());
            ProductImageDto replacedRef2 = productService.uploadImage(
                principal, createdProductId, ProductImageRole.REFERENCE, 2, pngFile("ref2-v2.png", (byte) 66)
            );
            assertEquals(2, replacedRef2.sortOrder());

            // 4. Remove Reference image 3
            Long ref3Id = productService.getProduct(principal, createdProductId).referenceImages()
                .stream().filter(i -> i.sortOrder() == 3).findFirst().orElseThrow().id();
            productService.deleteImage(principal, createdProductId, ref3Id);
            assertEquals(3, productService.getProduct(principal, createdProductId).referenceImages().size());

            // 5. Edit existing product + receive stock
            ProductManagementDto edited = productService.updateProduct(principal, createdProductId, new UpsertProductRequest(
                sku, "Kundan Bridal Necklace", "Bridal", "22K",
                new BigDecimal("25.000"), new BigDecimal("2.500"), new BigDecimal("20000.00"),
                new BigDecimal("600.00"), new BigDecimal("3.00"), new BigDecimal("165000.00"),
                4, 2
            ));
            assertEquals("Kundan Bridal Necklace", edited.name());
            assertEquals(4, edited.availableQty());

            ProductManagementDto stocked = productService.receiveStock(principal, createdProductId, new ReceiveStockRequest(2, "Restock"));
            assertEquals(6, stocked.availableQty());

            // 6. Verify Firqui synchronization failure + idempotent retry without creating duplicates
            AtomicBoolean shouldFail = new AtomicBoolean(true);
            AtomicInteger remoteCreates = new AtomicInteger(0);
            List<FirquiProductSyncPayload> receivedPayloads = new ArrayList<>();
            FirquiProductSyncClient mockClient = payload -> {
                receivedPayloads.add(payload);
                if (shouldFail.get()) {
                    throw new RuntimeException("Firqui temporarily unreachable");
                }
                if (payload.existingFirquiProductId() == null) {
                    remoteCreates.incrementAndGet();
                    return FirquiSyncResult.synced("FQ-EXT-9001");
                }
                return FirquiSyncResult.synced(payload.existingFirquiProductId());
            };

            FirquiProductSyncService syncService = new FirquiProductSyncService(
                productRepository, productImageRepository, organizationRepository,
                goldRateService, calculationService, mockClient, true, "https://firqui.example.com"
            );

            // Attempt 1 fails -> product remains saved in PostgreSQL with FAILED status
            syncService.trySync(1L, createdProductId);
            ProductManagementDto afterFail = productService.getProduct(principal, createdProductId);
            assertEquals(FirquiSyncStatus.FAILED, afterFail.firquiSyncStatus());
            assertTrue(afterFail.firquiLastError().contains("Firqui temporarily unreachable"));
            assertNull(afterFail.firquiProductId());

            // Retry succeeds -> creates remote product once and records external ID
            shouldFail.set(false);
            syncService.trySync(1L, createdProductId);
            ProductManagementDto afterRetry = productService.getProduct(principal, createdProductId);
            assertEquals(FirquiSyncStatus.SYNCED, afterRetry.firquiSyncStatus());
            assertEquals("FQ-EXT-9001", afterRetry.firquiProductId());
            assertNull(afterRetry.firquiLastError());
            assertEquals(1, remoteCreates.get());

            // Subsequent edit sync reuses existingFirquiProductId -> zero duplicate creations
            syncService.trySync(1L, createdProductId);
            assertEquals(1, remoteCreates.get());
            assertEquals("FQ-EXT-9001", receivedPayloads.get(receivedPayloads.size() - 1).existingFirquiProductId());

            productImageRepository.findByOrganizationIdAndProductIdOrderBySortOrderAsc(1L, createdProductId)
                .forEach(img -> createdStorageKeys.add(img.getStorageKey()));
        } finally {
            createdStorageKeys.forEach(imageStorageService::deleteQuietly);
            if (createdProductId != null) {
                jdbcTemplate.update("DELETE FROM inventory_movements WHERE product_id = ?", createdProductId);
                productRepository.deleteById(createdProductId);
            }
        }
    }

    @Test
    void removeProductWithoutAndWithHistoricalOrdersPreservesInvoicesAndSupportsFirquiRemovalRetry() throws Exception {
        String noOrderSku = "IT-REM-NOORD-" + System.nanoTime();
        String withOrderSku = "IT-REM-ORD-" + System.nanoTime();
        Long noOrderId = null;
        Long withOrderId = null;
        Long saleId = null;
        Long invoiceId = null;
        List<String> createdStorageKeys = new ArrayList<>();

        try {
            // A. Remove product without previous orders
            ProductManagementDto p1 = productService.createProduct(principal, new UpsertProductRequest(
                noOrderSku, "Simple Studs", "Earring", "22K",
                new BigDecimal("3.000"), BigDecimal.ZERO, BigDecimal.ZERO,
                new BigDecimal("400.00"), new BigDecimal("2.00"), new BigDecimal("20000.00"),
                2, 1
            ));
            noOrderId = p1.id();

            RemoveProductResponse r1 = productService.removeProduct(principal, noOrderId);
            assertTrue(r1.archived());
            assertEquals(FirquiSyncStatus.REMOVED, r1.firquiSyncStatus());
            Long finalNoOrderId = noOrderId;
            assertTrue(productService.listProducts(principal, "").stream().noneMatch(p -> p.id().equals(finalNoOrderId)));
            assertTrue(inventoryService.listItems(principal).stream().noneMatch(p -> p.id().equals(finalNoOrderId)));

            // Duplicate removal must be rejected safely
            BusinessException dupRem = assertThrows(BusinessException.class, () -> productService.removeProduct(principal, finalNoOrderId));
            assertEquals("PRODUCT_ALREADY_REMOVED", dupRem.getCode());

            // Reusing the SKU of a removed (archived) product must succeed while keeping archived row intact
            ProductManagementDto recreated = productService.createProduct(principal, new UpsertProductRequest(
                noOrderSku, "Simple Studs Reissued", "Earring", "22K",
                new BigDecimal("3.200"), BigDecimal.ZERO, BigDecimal.ZERO,
                new BigDecimal("420.00"), new BigDecimal("2.00"), new BigDecimal("21000.00"),
                2, 1
            ));
            assertNotEquals(noOrderId, recreated.id());
            assertEquals(noOrderSku, recreated.sku());
            jdbcTemplate.update("DELETE FROM inventory_movements WHERE product_id = ?", recreated.id());
            productRepository.deleteById(recreated.id());

            // B. Create product with image, sync to Firqui, sell it on an invoice, then remove it
            ProductManagementDto p2 = productService.createProduct(principal, new UpsertProductRequest(
                withOrderSku, "Heritage Bangle", "Bangle", "22K",
                new BigDecimal("14.000"), BigDecimal.ZERO, BigDecimal.ZERO,
                new BigDecimal("500.00"), new BigDecimal("2.50"), new BigDecimal("92000.00"),
                3, 1
            ));
            withOrderId = p2.id();
            productService.uploadImage(principal, withOrderId, ProductImageRole.MAIN, 0, pngFile("bangle.png", (byte) 77));

            AtomicBoolean failRemoval = new AtomicBoolean(true);
            AtomicInteger remoteRemovals = new AtomicInteger(0);
            FirquiProductSyncClient mockClient = new FirquiProductSyncClient() {
                @Override
                public FirquiSyncResult syncProduct(FirquiProductSyncPayload payload) {
                    return FirquiSyncResult.synced("FQ-BANGLE-77");
                }

                @Override
                public FirquiSyncResult removeOrUnpublishProduct(FirquiProductRemovalPayload payload) {
                    if (failRemoval.get()) {
                        throw new RuntimeException("Firqui removal timeout");
                    }
                    remoteRemovals.incrementAndGet();
                    assertEquals("FQ-BANGLE-77", payload.existingFirquiProductId());
                    return FirquiSyncResult.removed(payload.existingFirquiProductId());
                }
            };

            FirquiProductSyncService syncService = new FirquiProductSyncService(
                productRepository, productImageRepository, organizationRepository,
                goldRateService, calculationService, mockClient, true, "https://firqui.example.com"
            );
            syncService.trySync(1L, withOrderId);
            assertEquals(FirquiSyncStatus.SYNCED, productService.getProduct(principal, withOrderId).firquiSyncStatus());

            // Record historical sale/invoice referencing this product
            SaleResponse saleRes = saleService.createSale(principal, new CreateSaleRequest(
                null, true, List.of(new SaleLineRequest(withOrderId, withOrderSku, 1)),
                BigDecimal.ZERO, BigDecimal.ZERO, false, "CASH", null, null, null, null,
                "Historical order before removal", "it-rem-sale-" + System.nanoTime()
            ), null);
            saleId = saleRes.sale().id();
            invoiceId = saleRes.invoice().id();

            // Remove product -> soft-deleted locally, Firqui removal initially fails -> REMOVAL_FAILED
            RemoveProductResponse r2 = productService.removeProduct(principal, withOrderId);
            assertTrue(r2.archived());
            assertEquals(FirquiSyncStatus.PENDING_REMOVAL, r2.firquiSyncStatus());

            syncService.trySyncRemoval(1L, withOrderId);
            RemoveProductResponse afterFail = productService.getRemovalStatus(principal, withOrderId);
            assertEquals(FirquiSyncStatus.REMOVAL_FAILED, afterFail.firquiSyncStatus());
            assertTrue(afterFail.firquiLastError().contains("Firqui removal timeout"));

            // Retry succeeds -> REMOVED, idempotent on subsequent retry
            failRemoval.set(false);
            syncService.trySyncRemoval(1L, withOrderId);
            RemoveProductResponse afterRetry = productService.getRemovalStatus(principal, withOrderId);
            assertEquals(FirquiSyncStatus.REMOVED, afterRetry.firquiSyncStatus());
            assertEquals(1, remoteRemovals.get());

            syncService.trySyncRemoval(1L, withOrderId);
            assertEquals(1, remoteRemovals.get());

            // Verify removed from active list and New Sale selection
            Long finalWithOrderId = withOrderId;
            assertTrue(productService.listProducts(principal, "").stream().noneMatch(p -> p.id().equals(finalWithOrderId)));
            assertTrue(inventoryService.listItems(principal).stream().noneMatch(p -> p.id().equals(finalWithOrderId)));

            // Verify historical invoice and inventory movements remain intact
            InvoiceDto preservedInvoice = invoiceService.getById(1L, invoiceId);
            assertEquals(1, preservedInvoice.items().size());
            assertEquals(withOrderSku, preservedInvoice.items().get(0).sku());
            assertEquals("Heritage Bangle", preservedInvoice.items().get(0).productName());
            assertFalse(movementRepository.findByOrganizationIdAndProductIdOrderByCreatedAtDesc(1L, withOrderId).isEmpty());

            productImageRepository.findByOrganizationIdAndProductIdOrderBySortOrderAsc(1L, withOrderId)
                .forEach(img -> createdStorageKeys.add(img.getStorageKey()));
        } finally {
            createdStorageKeys.forEach(imageStorageService::deleteQuietly);
            if (invoiceId != null) {
                jdbcTemplate.update("DELETE FROM payments WHERE invoice_id = ?", invoiceId);
                jdbcTemplate.update("DELETE FROM invoice_items WHERE invoice_id = ?", invoiceId);
                jdbcTemplate.update("DELETE FROM invoices WHERE id = ?", invoiceId);
            }
            if (saleId != null) {
                jdbcTemplate.update("DELETE FROM sales WHERE id = ?", saleId);
            }
            if (withOrderId != null) {
                jdbcTemplate.update("DELETE FROM inventory_movements WHERE product_id = ?", withOrderId);
                productRepository.deleteById(withOrderId);
            }
            if (noOrderId != null) {
                jdbcTemplate.update("DELETE FROM inventory_movements WHERE product_id = ?", noOrderId);
                productRepository.deleteById(noOrderId);
            }
        }
    }

    private static MockMultipartFile pngFile(String filename, byte uniqueByte) {
        // Valid 8-byte PNG signature + distinct payload bytes
        byte[] content = new byte[] {
            (byte) 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A,
            0x00, 0x00, 0x00, 0x0D, 0x49, 0x48, 0x44, 0x52,
            uniqueByte, (byte) (uniqueByte + 1), (byte) (uniqueByte + 2)
        };
        return new MockMultipartFile("file", filename, "image/png", content);
    }

    @Test
    void supportsFirquiFieldsAutoSkuVideoMediaOrderingStatusLifecycleAndPermanentDelete() throws Exception {
        Long p1Id = null;
        Long p2Id = null;
        List<String> storageKeys = new ArrayList<>();

        try {
            // 1. Auto-generate unique JW-NNN SKU when blank
            String nextSku1 = productService.generateNextSku(principal);
            assertTrue(nextSku1.matches("^JW-\\d{3,}$"));

            ProductManagementDto draft = productService.createProduct(principal, new UpsertProductRequest(
                null,
                "Rogue Pearl Drop Earrings",
                "Earrings",
                "22K",
                new BigDecimal("8.500"),
                new BigDecimal("1.500"),
                new BigDecimal("2500.00"),
                new BigDecimal("500.00"),
                new BigDecimal("2.50"),
                new BigDecimal("42000.00"),
                4,
                1,
                "Pearls Gone Rogue",
                "<p><b>Handcrafted</b> freshwater pearls<script>alert(1)</script></p>",
                "18K gold plated brass",
                "Freshwater pearl",
                List.of("16 inch", "adjustable"),
                "Gold",
                "Keep away from perfume.",
                List.of("Hypoallergenic", "Nickel free"),
                new BigDecimal("54999.00"),
                new BigDecimal("62000.00"),
                "In Stock",
                null,
                "pearl, earrings, statement",
                ProductStatus.DRAFT
            ));
            p1Id = draft.id();
            assertEquals(nextSku1, draft.sku());
            assertEquals(ProductStatus.DRAFT, draft.status());
            assertEquals("Pearls Gone Rogue", draft.collection());
            assertEquals("18K gold plated brass", draft.material());
            assertEquals("Freshwater pearl", draft.gemstone());
            assertEquals(List.of("16 inch", "adjustable"), draft.measurement());
            assertEquals("Gold", draft.color());
            assertEquals(List.of("Hypoallergenic", "Nickel free"), draft.productDetailsHighlights());
            assertEquals(new BigDecimal("54999.00"), draft.sellingPrice());
            assertEquals(new BigDecimal("62000.00"), draft.comparePrice());
            assertFalse(draft.description().contains("<script>"));
            assertTrue(draft.description().contains("<b>Handcrafted</b>"));

            // Draft must NOT show up in New Sale POS inventory list
            Long finalP1Id = p1Id;
            assertTrue(inventoryService.listItems(principal).stream().noneMatch(item -> item.id().equals(finalP1Id)));

            // Second product gets a strictly different auto-generated SKU
            ProductManagementDto second = productService.createProduct(principal, new UpsertProductRequest(
                null, "Second Draft Ring", "Rings", "22K",
                new BigDecimal("4.000"), BigDecimal.ZERO, BigDecimal.ZERO,
                new BigDecimal("400.00"), new BigDecimal("2.00"), new BigDecimal("25000.00"),
                2, 1, null, null, null, null, null, null, null, null,
                new BigDecimal("31000.00"), null, "In Stock", null, null, ProductStatus.DRAFT
            ));
            p2Id = second.id();
            assertNotEquals(draft.sku(), second.sku());

            // 2. Upload Main image, 1 Reference image, and 2 Videos (MP4)
            ProductImageDto mainImg = productService.uploadImage(principal, p1Id, ProductImageRole.MAIN, 0, pngFile("main.png", (byte) 31));
            ProductImageDto refImg = productService.uploadImage(principal, p1Id, ProductImageRole.REFERENCE, 1, pngFile("ref1.png", (byte) 32));
            ProductImageDto vid1 = productService.uploadImage(principal, p1Id, ProductImageRole.VIDEO, null, mp4File("clip1.mp4", (byte) 41));
            ProductImageDto vid2 = productService.uploadImage(principal, p1Id, ProductImageRole.VIDEO, null, mp4File("clip2.mp4", (byte) 42));
            assertEquals("video", vid1.mediaType());
            assertEquals(2, productService.getProduct(principal, p1Id).videos().size());

            // Reorder: swap reference to MAIN and reverse videos
            ProductManagementDto reordered = productService.reorderMedia(
                principal, p1Id, List.of(refImg.id(), mainImg.id(), vid2.id(), vid1.id())
            );
            assertEquals(refImg.id(), reordered.mainImage().id());
            assertEquals(vid2.id(), reordered.videos().get(0).id());
            assertEquals(vid1.id(), reordered.videos().get(1).id());

            // 3. Status lifecycle: DRAFT -> PUBLISHED -> ARCHIVED -> PUBLISHED (restore) -> DRAFT (unpublish)
            ProductManagementDto pub = productService.changeStatus(principal, p1Id, ProductStatus.PUBLISHED);
            assertEquals(ProductStatus.PUBLISHED, pub.status());
            assertTrue(inventoryService.listItems(principal).stream().anyMatch(item -> item.id().equals(finalP1Id)));

            ProductManagementDto arch = productService.changeStatus(principal, p1Id, ProductStatus.ARCHIVED);
            assertEquals(ProductStatus.ARCHIVED, arch.status());
            assertFalse(arch.active());

            ProductManagementDto restored = productService.changeStatus(principal, p1Id, ProductStatus.PUBLISHED);
            assertEquals(ProductStatus.PUBLISHED, restored.status());
            assertTrue(restored.active());

            ProductManagementDto unpub = productService.changeStatus(principal, p1Id, ProductStatus.DRAFT);
            assertEquals(ProductStatus.DRAFT, unpub.status());

            // 4. Permanent delete cleans up product without historical orders
            productImageRepository.findByOrganizationIdAndProductIdOrderBySortOrderAsc(1L, p1Id)
                .forEach(img -> storageKeys.add(img.getStorageKey()));
            productService.deleteProductPermanently(principal, p1Id);
            p1Id = null;
            assertTrue(productRepository.findById(finalP1Id).isEmpty());
        } finally {
            storageKeys.forEach(imageStorageService::deleteQuietly);
            if (p1Id != null) {
                jdbcTemplate.update("DELETE FROM inventory_movements WHERE product_id = ?", p1Id);
                productRepository.deleteById(p1Id);
            }
            if (p2Id != null) {
                jdbcTemplate.update("DELETE FROM inventory_movements WHERE product_id = ?", p2Id);
                productRepository.deleteById(p2Id);
            }
        }
    }

    private static MockMultipartFile mp4File(String filename, byte uniqueByte) {
        byte[] content = new byte[] {
            0x00, 0x00, 0x00, 0x18, 'f', 't', 'y', 'p', 'm', 'p', '4', '2',
            uniqueByte, (byte) (uniqueByte + 1), (byte) (uniqueByte + 2), 0x00
        };
        return new MockMultipartFile("file", filename, "video/mp4", content);
    }
}
