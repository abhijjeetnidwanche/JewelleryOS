package com.Genexa.JewelleryOS_backend.exchanges;

import jakarta.validation.constraints.*;
import java.math.BigDecimal;
import java.time.Instant;

public final class ExchangeDtos {
    private ExchangeDtos() {}

    public record OldGoldExchangeRequest(
        Long customerId,

        @NotNull(message = "Gross weight is required")
        @DecimalMin(value = "0.001", message = "Gross weight must be greater than 0")
        BigDecimal grossWeight,

        @DecimalMin(value = "0.000", message = "Stone/deduction weight cannot be negative")
        BigDecimal stoneWeight,

        @NotNull(message = "Purity touch is required")
        @Min(value = 1, message = "Purity touch must be between 1 and 1000")
        @Max(value = 1000, message = "Purity touch must be between 1 and 1000")
        Integer purityTouch,

        @Size(max = 30)
        String purityLabel,

        @Size(max = 150)
        String testingResult,

        @DecimalMin(value = "0.00", message = "Deduction percentage cannot be negative")
        @DecimalMax(value = "100.00", message = "Deduction percentage cannot exceed 100")
        BigDecimal deductionPercent,

        @Size(max = 500)
        String notes
    ) {}

    public record OldGoldExchangeDto(
        Long id,
        Long saleId,
        Long invoiceId,
        Long customerId,
        BigDecimal grossWeight,
        BigDecimal stoneWeight,
        BigDecimal netGoldWeight,
        Integer purityTouch,
        String purityLabel,
        String testingResult,
        BigDecimal fineWeight,
        BigDecimal applicableGoldRate,
        BigDecimal grossExchangeValue,
        BigDecimal deductionPercent,
        BigDecimal deductionAmount,
        BigDecimal finalExchangeAmount,
        String notes,
        Instant createdAt
    ) {
        public static OldGoldExchangeDto from(OldGoldExchange e) {
            return new OldGoldExchangeDto(
                e.getId(),
                e.getSaleId(),
                e.getInvoiceId(),
                e.getCustomerId(),
                e.getGrossWeight(),
                e.getStoneWeight(),
                e.getNetGoldWeight(),
                e.getPurityTouch(),
                e.getPurityLabel(),
                e.getTestingResult(),
                e.getFineWeight(),
                e.getApplicableGoldRate(),
                e.getGrossExchangeValue(),
                e.getDeductionPercent(),
                e.getDeductionAmount(),
                e.getFinalExchangeAmount(),
                e.getNotes(),
                e.getCreatedAt()
            );
        }
    }
}
