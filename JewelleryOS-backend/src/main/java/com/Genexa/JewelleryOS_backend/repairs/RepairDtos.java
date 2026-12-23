package com.Genexa.JewelleryOS_backend.repairs;

import jakarta.validation.constraints.*;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;

public final class RepairDtos {
    private RepairDtos() {}

    public record CreateRepairRequest(
        Long customerId,

        @NotBlank(message = "Customer is required")
        @Size(max = 150, message = "Customer name must be at most 150 characters")
        String customerName,

        @NotBlank(message = "Item is required")
        @Size(max = 180, message = "Item name must be at most 180 characters")
        String itemName,

        @Size(max = 2000, message = "Issue and instructions must be at most 2000 characters")
        String issueInstructions,

        @DecimalMin(value = "0.00", message = "Estimate cannot be negative")
        BigDecimal estimatedAmount,

        LocalDate promisedDate,

        @Size(max = 100, message = "Idempotency key must be at most 100 characters")
        String idempotencyKey
    ) {}

    public record UpdateRepairStatusRequest(
        @NotBlank(message = "Status is required")
        String status
    ) {}

    public record RepairDto(
        Long id,
        String repairNumber,
        Long customerId,
        String customerName,
        String itemName,
        String issueInstructions,
        BigDecimal estimatedAmount,
        LocalDate promisedDate,
        String status,
        Instant createdAt,
        Instant updatedAt
    ) {
        public static RepairDto from(Repair r) {
            return new RepairDto(
                r.getId(),
                r.getRepairNumber(),
                r.getCustomerId(),
                r.getCustomerName(),
                r.getItemName(),
                r.getIssueInstructions(),
                r.getEstimatedAmount(),
                r.getPromisedDate(),
                r.getStatus(),
                r.getCreatedAt(),
                r.getUpdatedAt()
            );
        }
    }
}
