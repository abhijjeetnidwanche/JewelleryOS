package com.Genexa.JewelleryOS_backend.payments;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.Instant;

public final class PaymentDtos {
    private PaymentDtos() {}

    public record CreatePaymentRequest(
        @NotNull(message = "Invoice ID is required")
        Long invoiceId,

        @NotBlank(message = "Payment method is required")
        String paymentMethod,

        @NotNull(message = "Payment amount is required")
        @DecimalMin(value = "0.01", message = "Payment amount must be greater than 0")
        BigDecimal amount,

        @Size(max = 100)
        String referenceNumber,

        @Size(max = 500)
        String notes
    ) {}

    public record PaymentDto(
        Long id,
        Long saleId,
        Long invoiceId,
        Long customerId,
        String paymentMethod,
        BigDecimal amount,
        String referenceNumber,
        Instant paymentDate,
        String notes
    ) {
        public static PaymentDto from(Payment p) {
            return new PaymentDto(
                p.getId(),
                p.getSaleId(),
                p.getInvoiceId(),
                p.getCustomerId(),
                p.getPaymentMethod(),
                p.getAmount(),
                p.getReferenceNumber(),
                p.getPaymentDate(),
                p.getNotes()
            );
        }
    }
}
