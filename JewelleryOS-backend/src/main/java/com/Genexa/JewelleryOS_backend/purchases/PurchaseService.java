package com.Genexa.JewelleryOS_backend.purchases;

import com.Genexa.JewelleryOS_backend.common.BusinessException;
import com.Genexa.JewelleryOS_backend.common.ResourceNotFoundException;
import com.Genexa.JewelleryOS_backend.inventory.InventoryMovement;
import com.Genexa.JewelleryOS_backend.inventory.InventoryMovementRepository;
import com.Genexa.JewelleryOS_backend.products.Product;
import com.Genexa.JewelleryOS_backend.products.ProductRepository;
import com.Genexa.JewelleryOS_backend.purchases.PurchaseDtos.CreatePurchaseRequest;
import com.Genexa.JewelleryOS_backend.purchases.PurchaseDtos.PurchaseDto;
import com.Genexa.JewelleryOS_backend.security.TenantPrincipal;
import com.Genexa.JewelleryOS_backend.suppliers.Supplier;
import com.Genexa.JewelleryOS_backend.suppliers.SupplierRepository;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class PurchaseService {

    private final PurchaseRepository purchaseRepository;
    private final SupplierRepository supplierRepository;
    private final ProductRepository productRepository;
    private final InventoryMovementRepository movementRepository;

    public PurchaseService(
        PurchaseRepository purchaseRepository,
        SupplierRepository supplierRepository,
        ProductRepository productRepository,
        InventoryMovementRepository movementRepository
    ) {
        this.purchaseRepository = purchaseRepository;
        this.supplierRepository = supplierRepository;
        this.productRepository = productRepository;
        this.movementRepository = movementRepository;
    }

    @Transactional(readOnly = true)
    public List<PurchaseDto> listPurchases(TenantPrincipal principal) {
        return purchaseRepository.findHistoryByOrganizationAndBranch(
            principal.organizationId(),
            principal.branchId()
        );
    }

    @Transactional(readOnly = true)
    public PurchaseDto getById(TenantPrincipal principal, Long purchaseId) {
        return purchaseRepository
            .findDtoById(purchaseId, principal.organizationId(), principal.branchId())
            .orElseThrow(() -> new ResourceNotFoundException("Purchase not found: " + purchaseId));
    }

    @Transactional
    public PurchaseDto createPurchase(
        TenantPrincipal principal,
        CreatePurchaseRequest req,
        String headerIdempotencyKey
    ) {
        String idempotencyKey = resolveIdempotencyKey(req.idempotencyKey(), headerIdempotencyKey);
        if (idempotencyKey != null) {
            Optional<Purchase> existing = purchaseRepository
                .findByOrganizationIdAndIdempotencyKey(principal.organizationId(), idempotencyKey);
            if (existing.isPresent()) {
                return getById(principal, existing.get().getId());
            }
        }

        Supplier supplier = supplierRepository
            .findByIdForUpdate(principal.organizationId(), req.supplierId())
            .orElseThrow(() -> new ResourceNotFoundException("Supplier not found: " + req.supplierId()));

        // Re-check after acquiring supplier row lock to serialize concurrent retries with the same key
        if (idempotencyKey != null) {
            Optional<Purchase> existingAfterLock = purchaseRepository
                .findByOrganizationIdAndIdempotencyKey(principal.organizationId(), idempotencyKey);
            if (existingAfterLock.isPresent()) {
                return getById(principal, existingAfterLock.get().getId());
            }
        }

        Product product = productRepository
            .findByIdForUpdate(principal.organizationId(), principal.branchId(), req.productId())
            .orElseThrow(() -> new ResourceNotFoundException("Product not found: " + req.productId()));

        int quantity = req.quantity();
        BigDecimal costPerItem = req.costPerItem().setScale(2, RoundingMode.HALF_UP);
        if (costPerItem.compareTo(BigDecimal.ZERO) <= 0) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "INVALID_COST",
                "Cost each must be greater than zero.");
        }

        BigDecimal paidAmount = req.paidAmount() == null
            ? BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP)
            : req.paidAmount().setScale(2, RoundingMode.HALF_UP);
        if (paidAmount.compareTo(BigDecimal.ZERO) < 0) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "INVALID_PAID_AMOUNT",
                "Paid amount cannot be negative.");
        }

        BigDecimal totalAmount = costPerItem
            .multiply(BigDecimal.valueOf(quantity))
            .setScale(2, RoundingMode.HALF_UP);

        if (paidAmount.compareTo(totalAmount) > 0) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "INVALID_PAID_AMOUNT",
                "Paid amount cannot exceed total purchase amount (" + totalAmount + ").");
        }

        BigDecimal balanceAmount = totalAmount
            .subtract(paidAmount)
            .setScale(2, RoundingMode.HALF_UP);

        String billNo = normalizeOptional(req.supplierBillNumber());
        Instant now = Instant.now();

        Purchase purchase = new Purchase();
        purchase.setOrganizationId(principal.organizationId());
        purchase.setBranchId(principal.branchId());
        purchase.setSupplierId(supplier.getId());
        purchase.setProductId(product.getId());
        purchase.setQuantity(quantity);
        purchase.setCostPerItem(costPerItem);
        purchase.setTotalAmount(totalAmount);
        purchase.setPaidAmount(paidAmount);
        purchase.setBalanceAmount(balanceAmount);
        purchase.setSupplierBillNumber(billNo);
        purchase.setPurchaseDate(now);
        purchase.setIdempotencyKey(idempotencyKey);
        purchase.setCreatedBy(principal.userId());
        purchase.setCreatedAt(now);
        Purchase savedPurchase = purchaseRepository.saveAndFlush(purchase);

        int qtyBefore = product.getAvailableQty();
        int qtyAfter = qtyBefore + quantity;
        product.setAvailableQty(qtyAfter);
        product.setCostPrice(costPerItem);
        product.setUpdatedAt(now);
        productRepository.save(product);

        supplier.setBalanceDue(supplier.getBalanceDue().add(balanceAmount).setScale(2, RoundingMode.HALF_UP));
        supplier.setUpdatedAt(now);
        supplierRepository.save(supplier);

        InventoryMovement movement = new InventoryMovement();
        movement.setOrganizationId(principal.organizationId());
        movement.setBranchId(principal.branchId());
        movement.setProductId(product.getId());
        movement.setMovementType("PURCHASE");
        movement.setQuantityDelta(quantity);
        movement.setQtyBefore(qtyBefore);
        movement.setQtyAfter(qtyAfter);
        movement.setReferenceType("PURCHASE");
        movement.setReferenceId(savedPurchase.getId());
        movement.setNotes(buildMovementNotes(supplier.getName(), billNo));
        movement.setCreatedBy(principal.userId());
        movement.setCreatedAt(now);
        movementRepository.save(movement);

        return new PurchaseDto(
            savedPurchase.getId(),
            supplier.getId(),
            supplier.getName(),
            product.getId(),
            product.getSku(),
            product.getName(),
            savedPurchase.getQuantity(),
            savedPurchase.getCostPerItem(),
            savedPurchase.getTotalAmount(),
            savedPurchase.getPaidAmount(),
            savedPurchase.getBalanceAmount(),
            savedPurchase.getSupplierBillNumber(),
            savedPurchase.getPurchaseDate(),
            savedPurchase.getCreatedAt()
        );
    }

    private static String buildMovementNotes(String supplierName, String billNo) {
        if (billNo == null) {
            return "Purchase from " + supplierName;
        }
        return "Purchase from " + supplierName + " (Bill: " + billNo + ")";
    }

    private static String normalizeOptional(String s) {
        if (s == null) return null;
        String t = s.trim();
        return t.isEmpty() ? null : t;
    }

    private static String resolveIdempotencyKey(String bodyKey, String headerKey) {
        String key = (headerKey != null && !headerKey.isBlank()) ? headerKey : bodyKey;
        if (key == null || key.isBlank()) {
            return null;
        }
        String trimmed = key.trim();
        return trimmed.length() > 100 ? trimmed.substring(0, 100) : trimmed;
    }
}
