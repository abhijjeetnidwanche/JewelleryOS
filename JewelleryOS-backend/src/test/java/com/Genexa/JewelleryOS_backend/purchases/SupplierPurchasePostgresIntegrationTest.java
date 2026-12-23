package com.Genexa.JewelleryOS_backend.purchases;

import static org.junit.jupiter.api.Assertions.*;

import com.Genexa.JewelleryOS_backend.common.BusinessException;
import com.Genexa.JewelleryOS_backend.inventory.InventoryMovement;
import com.Genexa.JewelleryOS_backend.inventory.InventoryMovementRepository;
import com.Genexa.JewelleryOS_backend.products.Product;
import com.Genexa.JewelleryOS_backend.products.ProductRepository;
import com.Genexa.JewelleryOS_backend.purchases.PurchaseDtos.CreatePurchaseRequest;
import com.Genexa.JewelleryOS_backend.purchases.PurchaseDtos.PurchaseDto;
import com.Genexa.JewelleryOS_backend.security.TenantPrincipal;
import com.Genexa.JewelleryOS_backend.suppliers.SupplierDtos.CreateSupplierRequest;
import com.Genexa.JewelleryOS_backend.suppliers.SupplierDtos.RecordSupplierPaymentRequest;
import com.Genexa.JewelleryOS_backend.suppliers.SupplierDtos.SupplierDto;
import com.Genexa.JewelleryOS_backend.suppliers.SupplierRepository;
import com.Genexa.JewelleryOS_backend.suppliers.SupplierService;
import java.math.BigDecimal;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest
@Transactional
class SupplierPurchasePostgresIntegrationTest {

    @Autowired private SupplierService supplierService;
    @Autowired private SupplierRepository supplierRepository;
    @Autowired private PurchaseService purchaseService;
    @Autowired private PurchaseRepository purchaseRepository;
    @Autowired private ProductRepository productRepository;
    @Autowired private InventoryMovementRepository movementRepository;

    private final TenantPrincipal principal = new TenantPrincipal(1L, "admin", "Showroom Admin", 1L, 1L, "ADMIN");

    @Test
    void supplierSavesValidatesRejectsDuplicatesAndSupportsIdempotency() {
        String suffix = String.valueOf(System.nanoTime()).substring(7, 13);
        String mobile = "9833" + suffix;
        String gstin = "27AABCS" + suffix.substring(0, 4) + "F1Z5";
        String key = "sup-int-" + System.nanoTime();

        SupplierDto created = supplierService.create(principal, new CreateSupplierRequest(
            "Shree Gold Refinery " + suffix,
            "+91 " + mobile.substring(0, 5) + "-" + mobile.substring(5),
            gstin.toLowerCase(),
            null
        ), key);

        assertNotNull(created.id());
        assertEquals(mobile, created.phone());
        assertEquals(gstin, created.gstin());
        assertEquals(new BigDecimal("0.00"), created.balanceDue());

        // Idempotent retry returns same supplier
        SupplierDto retried = supplierService.create(principal, new CreateSupplierRequest(
            "Shree Gold Refinery " + suffix, mobile, gstin, null
        ), key);
        assertEquals(created.id(), retried.id());

        // Duplicate name rejected
        BusinessException dupName = assertThrows(BusinessException.class, () ->
            supplierService.create(principal, new CreateSupplierRequest(
                "shree gold refinery " + suffix, null, null, null
            ), null)
        );
        assertEquals("DUPLICATE_SUPPLIER", dupName.getCode());

        // Duplicate phone variant rejected
        BusinessException dupPhone = assertThrows(BusinessException.class, () ->
            supplierService.create(principal, new CreateSupplierRequest(
                "Another Supplier " + suffix, "0" + mobile, null, null
            ), null)
        );
        assertEquals("DUPLICATE_SUPPLIER_PHONE", dupPhone.getCode());

        // Invalid GSTIN rejected
        BusinessException badGstin = assertThrows(BusinessException.class, () ->
            supplierService.create(principal, new CreateSupplierRequest(
                "Bad GSTIN Supplier " + suffix, null, "INVALIDGST", null
            ), null)
        );
        assertEquals("INVALID_GSTIN", badGstin.getCode());

        List<SupplierDto> all = supplierService.listSuppliers(1L);
        assertTrue(all.stream().anyMatch(s -> s.id().equals(created.id())));
    }

    @Test
    void purchaseUpdatesStockCostBalanceHistoryAndPreventsDuplicateStockAdditions() {
        String suffix = String.valueOf(System.nanoTime()).substring(7, 13);
        SupplierDto supplier = supplierService.create(principal, new CreateSupplierRequest(
            "Kalyan Bullion " + suffix, "9844" + suffix, null, null
        ), null);

        Product productBefore = productRepository.findByOrganizationIdAndSkuIgnoreCaseAndActiveTrue(1L, "NK-001")
            .orElseThrow();
        int initialQty = productBefore.getAvailableQty();

        String purchaseKey = "pur-int-" + System.nanoTime();
        CreatePurchaseRequest req = new CreatePurchaseRequest(
            supplier.id(),
            productBefore.getId(),
            3,
            new BigDecimal("121500.50"),
            new BigDecimal("100000.00"),
            "INV-SUP-" + suffix,
            null
        );

        PurchaseDto saved = purchaseService.createPurchase(principal, req, purchaseKey);
        assertNotNull(saved.id());
        assertEquals(new BigDecimal("364501.50"), saved.totalAmount());
        assertEquals(new BigDecimal("100000.00"), saved.paidAmount());
        assertEquals(new BigDecimal("264501.50"), saved.balanceAmount());
        assertEquals("NK-001", saved.productSku());
        assertEquals(supplier.name(), saved.supplierName());

        Product productAfter = productRepository.findById(productBefore.getId()).orElseThrow();
        assertEquals(initialQty + 3, productAfter.getAvailableQty());
        assertEquals(new BigDecimal("121500.50"), productAfter.getCostPrice());

        // Duplicate submission with same Idempotency-Key must NOT increment stock or balance again
        PurchaseDto duplicate = purchaseService.createPurchase(principal, req, purchaseKey);
        assertEquals(saved.id(), duplicate.id());

        Product productAfterDup = productRepository.findById(productBefore.getId()).orElseThrow();
        assertEquals(initialQty + 3, productAfterDup.getAvailableQty());

        SupplierDto supplierAfter = supplierService.getById(1L, supplier.id());
        assertEquals(new BigDecimal("264501.50"), supplierAfter.balanceDue());

        // Record supplier payment reduces balanceDue
        SupplierDto afterPayment = supplierService.recordPayment(
            principal,
            supplier.id(),
            new RecordSupplierPaymentRequest(new BigDecimal("64501.50"))
        );
        assertEquals(new BigDecimal("200000.00"), afterPayment.balanceDue());

        // Inventory movement was recorded for PURCHASE
        List<InventoryMovement> movements = movementRepository
            .findByOrganizationIdAndProductIdOrderByCreatedAtDesc(1L, productBefore.getId());
        assertTrue(movements.stream().anyMatch(m ->
            "PURCHASE".equals(m.getMovementType())
                && "PURCHASE".equals(m.getReferenceType())
                && saved.id().equals(m.getReferenceId())
                && m.getQuantityDelta() == 3
        ));

        // Overpayment rejected
        BusinessException overpayEx = assertThrows(BusinessException.class, () ->
            purchaseService.createPurchase(principal, new CreatePurchaseRequest(
                supplier.id(),
                productBefore.getId(),
                1,
                new BigDecimal("5000.00"),
                new BigDecimal("6000.00"),
                "OVERPAY",
                null
            ), null)
        );
        assertEquals("INVALID_PAID_AMOUNT", overpayEx.getCode());
        assertEquals(initialQty + 3, productRepository.findById(productBefore.getId()).orElseThrow().getAvailableQty());
        assertTrue(purchaseRepository.findById(saved.id()).isPresent());
        assertTrue(supplierRepository.findById(supplier.id()).isPresent());
    }
}
