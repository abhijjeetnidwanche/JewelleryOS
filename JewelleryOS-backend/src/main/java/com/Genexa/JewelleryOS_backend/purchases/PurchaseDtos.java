package com.Genexa.JewelleryOS_backend.purchases;

import jakarta.validation.constraints.*;
import java.math.BigDecimal;
import java.time.Instant;

public final class PurchaseDtos {
    private PurchaseDtos() {}

    public record CreatePurchaseRequest(
        @NotNull(message = "Supplier is required")
        Long supplierId,

        @NotNull(message = "Item is required")
        Long productId,

        @NotNull(message = "Quantity is required")
        @Min(value = 1, message = "Quantity must be at least 1")
        Integer quantity,

        @NotNull(message = "Cost each is required")
        @DecimalMin(value = "0.01", message = "Cost each must be greater than zero")
        BigDecimal costPerItem,

        @DecimalMin(value = "0.00", message = "Paid amount cannot be negative")
        BigDecimal paidAmount,

        @Size(max = 80, message = "Supplier bill number must be at most 80 characters")
        String supplierBillNumber,

        @Size(max = 100, message = "Idempotency key must be at most 100 characters")
        String idempotencyKey
    ) {}

    public record PurchaseDto(
        Long id,
        Long supplierId,
        String supplierName,
        Long productId,
        String productSku,
        String productName,
        Integer quantity,
        BigDecimal costPerItem,
        BigDecimal totalAmount,
        BigDecimal paidAmount,
        BigDecimal balanceAmount,
        String supplierBillNumber,
        Instant purchaseDate,
        Instant createdAt
    ) {}
}
