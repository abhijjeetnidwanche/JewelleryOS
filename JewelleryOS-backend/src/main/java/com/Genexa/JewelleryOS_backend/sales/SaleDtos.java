package com.Genexa.JewelleryOS_backend.sales;

import com.Genexa.JewelleryOS_backend.exchanges.ExchangeDtos.OldGoldExchangeRequest;
import com.Genexa.JewelleryOS_backend.invoices.InvoiceDtos.InvoiceDto;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

public final class SaleDtos {
    private SaleDtos() {}

    public record SaleLineRequest(
        Long productId,
        @NotBlank(message = "SKU is required") String sku,
        @NotNull(message = "Quantity is required")
        @Min(value = 1, message = "Quantity must be at least 1")
        Integer quantity
    ) {}

    public record PaymentEntryRequest(
        @NotBlank(message = "Payment method is required") String paymentMethod,
        @NotNull(message = "Payment amount is required")
        @DecimalMin(value = "0.01", message = "Payment amount must be greater than 0")
        BigDecimal amount,
        @Size(max = 100) String referenceNumber,
        @Size(max = 500) String notes
    ) {}

    public record CreateSaleRequest(
        Long customerId,
        Boolean walkInCustomer,

        @NotEmpty(message = "Add at least one item to create a sale")
        List<@Valid SaleLineRequest> items,

        @DecimalMin(value = "0.00", message = "Discount percentage cannot be negative")
        @DecimalMax(value = "100.00", message = "Discount percentage cannot exceed 100")
        BigDecimal discountPercent,

        @DecimalMin(value = "0.00", message = "Additional charges cannot be negative")
        BigDecimal additionalCharges,

        Boolean interstate,

        String paymentMethod,

        @DecimalMin(value = "0.00", message = "Amount received cannot be negative")
        BigDecimal amountReceived,

        @Size(max = 100)
        String paymentReference,

        List<@Valid PaymentEntryRequest> payments,

        @Valid
        OldGoldExchangeRequest oldGoldExchange,

        @Size(max = 500)
        String notes,

        @Size(max = 100)
        String idempotencyKey
    ) {}

    public record SaleSummaryDto(
        Long id,
        String invoiceNumber,
        Long invoiceId,
        Long customerId,
        String customerName,
        String customerMobile,
        Instant saleDate,
        BigDecimal subtotal,
        BigDecimal discountPercent,
        BigDecimal discountAmount,
        BigDecimal gstAmount,
        BigDecimal grossTotal,
        BigDecimal oldGoldExchangeAmount,
        BigDecimal netPayableTotal,
        BigDecimal amountReceived,
        BigDecimal balanceDue,
        String paymentStatus,
        String status
    ) {}

    public record SaleResponse(
        SaleSummaryDto sale,
        InvoiceDto invoice
    ) {}
}
