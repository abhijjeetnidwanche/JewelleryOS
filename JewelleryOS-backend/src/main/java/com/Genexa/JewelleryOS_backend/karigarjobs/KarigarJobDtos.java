package com.Genexa.JewelleryOS_backend.karigarjobs;

import jakarta.validation.constraints.*;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;

public final class KarigarJobDtos {
    private KarigarJobDtos() {}

    public record CreateKarigarJobRequest(
        @NotBlank(message = "Karigar name is required")
        @Size(max = 150, message = "Karigar name must be at most 150 characters")
        String karigarName,

        @NotBlank(message = "Design is required")
        @Size(max = 300, message = "Design must be at most 300 characters")
        String design,

        @NotNull(message = "Metal issued (g) is required")
        @DecimalMin(value = "0.000", message = "Metal issued cannot be negative")
        BigDecimal metalIssued,

        @DecimalMin(value = "0.000", message = "Received back weight cannot be negative")
        BigDecimal metalReceived,

        LocalDate dueDate,

        @Size(max = 100, message = "Idempotency key must be at most 100 characters")
        String idempotencyKey
    ) {}

    public record UpdateKarigarJobRequest(
        @NotBlank(message = "Karigar name is required")
        @Size(max = 150, message = "Karigar name must be at most 150 characters")
        String karigarName,

        @NotBlank(message = "Design is required")
        @Size(max = 300, message = "Design must be at most 300 characters")
        String design,

        @NotNull(message = "Metal issued (g) is required")
        @DecimalMin(value = "0.000", message = "Metal issued cannot be negative")
        BigDecimal metalIssued,

        @NotNull(message = "Received back weight is required")
        @DecimalMin(value = "0.000", message = "Received back weight cannot be negative")
        BigDecimal metalReceived,

        LocalDate dueDate,

        @Size(max = 30, message = "Status must be at most 30 characters")
        String status
    ) {}

    public record UpdateReceivedMetalRequest(
        @NotNull(message = "Received back weight is required")
        @DecimalMin(value = "0.000", message = "Received back weight cannot be negative")
        BigDecimal metalReceived
    ) {}

    public record UpdateKarigarJobStatusRequest(
        @NotBlank(message = "Status is required")
        String status
    ) {}

    public record KarigarJobDto(
        Long id,
        String jobNumber,
        String karigarName,
        String design,
        BigDecimal metalIssued,
        BigDecimal metalReceived,
        BigDecimal remainingMetal,
        LocalDate dueDate,
        String status,
        Instant createdAt,
        Instant updatedAt
    ) {
        public static KarigarJobDto from(KarigarJob job) {
            return new KarigarJobDto(
                job.getId(),
                job.getJobNumber(),
                job.getKarigarName(),
                job.getDesign(),
                job.getMetalIssued(),
                job.getMetalReceived(),
                job.getRemainingMetal(),
                job.getDueDate(),
                job.getStatus(),
                job.getCreatedAt(),
                job.getUpdatedAt()
            );
        }
    }
}
