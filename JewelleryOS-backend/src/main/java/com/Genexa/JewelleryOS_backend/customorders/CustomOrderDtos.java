package com.Genexa.JewelleryOS_backend.customorders;

import jakarta.validation.constraints.*;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;

public final class CustomOrderDtos {
    private CustomOrderDtos() {}

    public record CreateCustomOrderRequest(
        Long customerId,

        @NotBlank(message = "Customer is required")
        @Size(max = 150, message = "Customer name must be at most 150 characters")
        String customerName,

        @NotBlank(message = "Design and metal is required")
        @Size(max = 300, message = "Design and metal must be at most 300 characters")
        String designAndMetal,

        @NotNull(message = "Quoted price is required")
        @DecimalMin(value = "0.00", message = "Quoted price cannot be negative")
        BigDecimal quotedPrice,

        @DecimalMin(value = "0.00", message = "Advance received cannot be negative")
        BigDecimal advanceReceived,

        LocalDate promisedDate,

        OrderSource orderSource,

        @Size(max = 100, message = "External order ID must be at most 100 characters")
        String externalOrderId,

        @Size(max = 100, message = "Idempotency key must be at most 100 characters")
        String idempotencyKey
    ) {}

    public record UpdateCustomOrderRequest(
        Long customerId,

        @NotBlank(message = "Customer is required")
        @Size(max = 150, message = "Customer name must be at most 150 characters")
        String customerName,

        @NotBlank(message = "Design and metal is required")
        @Size(max = 300, message = "Design and metal must be at most 300 characters")
        String designAndMetal,

        @NotNull(message = "Quoted price is required")
        @DecimalMin(value = "0.00", message = "Quoted price cannot be negative")
        BigDecimal quotedPrice,

        @NotNull(message = "Advance received is required")
        @DecimalMin(value = "0.00", message = "Advance received cannot be negative")
        BigDecimal advanceReceived,

        LocalDate promisedDate,

        @Size(max = 30, message = "Status must be at most 30 characters")
        String status
    ) {}

    public record UpdateCustomOrderStatusRequest(
        @NotBlank(message = "Status is required")
        String status
    ) {}

    public record CustomOrderDto(
        Long id,
        String orderNumber,
        Long customerId,
        String customerName,
        String designAndMetal,
        BigDecimal quotedPrice,
        BigDecimal advanceReceived,
        BigDecimal balanceAmount,
        LocalDate promisedDate,
        String status,
        OrderSource orderSource,
        String externalOrderId,
        Instant createdAt,
        Instant updatedAt
    ) {
        public static CustomOrderDto from(CustomOrder o) {
            return new CustomOrderDto(
                o.getId(),
                o.getOrderNumber(),
                o.getCustomerId(),
                o.getCustomerName(),
                o.getDesignAndMetal(),
                o.getQuotedPrice(),
                o.getAdvanceReceived(),
                o.getBalanceAmount(),
                o.getPromisedDate(),
                o.getStatus(),
                o.getOrderSource(),
                o.getExternalOrderId(),
                o.getCreatedAt(),
                o.getUpdatedAt()
            );
        }
    }
}
