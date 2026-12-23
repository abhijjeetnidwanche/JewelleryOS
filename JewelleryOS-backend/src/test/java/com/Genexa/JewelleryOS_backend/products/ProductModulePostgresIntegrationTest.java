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
}
