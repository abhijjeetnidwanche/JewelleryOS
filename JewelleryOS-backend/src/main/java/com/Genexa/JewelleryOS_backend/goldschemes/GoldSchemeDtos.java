package com.Genexa.JewelleryOS_backend.goldschemes;

import jakarta.validation.constraints.*;
import java.math.BigDecimal;
import java.time.Instant;

public final class GoldSchemeDtos {
    private GoldSchemeDtos() {}

    public record CreateGoldSchemeRequest(
        Long customerId,

        @NotBlank(message = "Customer is required")
        @Size(max = 150, message = "Customer name must be at most 150 characters")
        String customerName,

        @NotBlank(message = "Plan name is required")
        @Size(max = 200, message = "Plan name must be at most 200 characters")
        String planName,

        @NotNull(message = "Monthly instalment is required")
        @DecimalMin(value = "0.01", message = "Monthly instalment must be greater than zero")
        BigDecimal monthlyInstalment,

        @Min(value = 0, message = "Instalments paid cannot be negative")
        Integer instalmentsPaid,

        @NotNull(message = "Total instalments is required")
        @Min(value = 1, message = "Total instalments must be greater than zero")
        Integer totalInstalments,

        @Size(max = 100, message = "Idempotency key must be at most 100 characters")
        String idempotencyKey
    ) {}

    public record UpdateGoldSchemeRequest(
        Long customerId,

        @NotBlank(message = "Customer is required")
        @Size(max = 150, message = "Customer name must be at most 150 characters")
        String customerName,

        @NotBlank(message = "Plan name is required")
        @Size(max = 200, message = "Plan name must be at most 200 characters")
        String planName,

        @NotNull(message = "Monthly instalment is required")
        @DecimalMin(value = "0.01", message = "Monthly instalment must be greater than zero")
        BigDecimal monthlyInstalment,

        @NotNull(message = "Instalments paid is required")
        @Min(value = 0, message = "Instalments paid cannot be negative")
        Integer instalmentsPaid,

        @NotNull(message = "Total instalments is required")
        @Min(value = 1, message = "Total instalments must be greater than zero")
        Integer totalInstalments
    ) {}

    public record UpdateInstalmentsRequest(
        @NotNull(message = "Instalments paid is required")
        @Min(value = 0, message = "Instalments paid cannot be negative")
        Integer instalmentsPaid
    ) {}

    public record GoldSchemeDto(
        Long id,
        String schemeNumber,
        Long customerId,
        String customerName,
        String planName,
        BigDecimal monthlyInstalment,
        Integer instalmentsPaid,
        Integer totalInstalments,
        Integer remainingInstalments,
        BigDecimal totalSchemeAmount,
        BigDecimal totalPaidAmount,
        BigDecimal remainingBalance,
        String status,
        Instant createdAt,
        Instant updatedAt
    ) {
        public static GoldSchemeDto from(GoldScheme scheme) {
            return new GoldSchemeDto(
                scheme.getId(),
                scheme.getSchemeNumber(),
                scheme.getCustomerId(),
                scheme.getCustomerName(),
                scheme.getPlanName(),
                scheme.getMonthlyInstalment(),
                scheme.getInstalmentsPaid(),
                scheme.getTotalInstalments(),
                scheme.getRemainingInstalments(),
                scheme.getTotalSchemeAmount(),
                scheme.getTotalPaidAmount(),
                scheme.getRemainingBalance(),
                scheme.getStatus(),
                scheme.getCreatedAt(),
                scheme.getUpdatedAt()
            );
        }
    }
}
