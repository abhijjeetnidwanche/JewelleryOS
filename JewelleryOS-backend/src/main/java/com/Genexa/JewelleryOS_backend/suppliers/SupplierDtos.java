package com.Genexa.JewelleryOS_backend.suppliers;

import jakarta.validation.constraints.*;
import java.math.BigDecimal;
import java.time.Instant;

public final class SupplierDtos {
    private SupplierDtos() {}

    public record CreateSupplierRequest(
        @NotBlank(message = "Supplier name is required")
        @Size(max = 150, message = "Supplier name must be at most 150 characters")
        String name,

        @Size(max = 20, message = "Phone number must be at most 20 characters")
        String phone,

        @Size(max = 20, message = "GSTIN must be at most 20 characters")
        String gstin,

        @Size(max = 100, message = "Idempotency key must be at most 100 characters")
        String idempotencyKey
    ) {}

    public record RecordSupplierPaymentRequest(
        @NotNull(message = "Payment amount is required")
        @DecimalMin(value = "0.01", message = "Payment amount must be greater than zero")
        BigDecimal amount
    ) {}

    public record SupplierDto(
        Long id,
        String name,
        String phone,
        String gstin,
        BigDecimal balanceDue,
        Instant createdAt,
        Instant updatedAt
    ) {
        public static SupplierDto from(Supplier s) {
            return new SupplierDto(
                s.getId(),
                s.getName(),
                s.getPhone(),
                s.getGstin(),
                s.getBalanceDue(),
                s.getCreatedAt(),
                s.getUpdatedAt()
            );
        }
    }
}
