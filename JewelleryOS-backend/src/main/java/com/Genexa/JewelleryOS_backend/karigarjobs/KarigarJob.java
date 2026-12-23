package com.Genexa.JewelleryOS_backend.karigarjobs;

import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity
@Table(name = "karigar_jobs")
@Getter
@Setter
@NoArgsConstructor
public class KarigarJob {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "organization_id", nullable = false)
    private Long organizationId;

    @Column(name = "branch_id", nullable = false)
    private Long branchId;

    @Column(name = "job_number", nullable = false, length = 40)
    private String jobNumber;

    @Column(name = "karigar_name", nullable = false, length = 150)
    private String karigarName;

    @Column(nullable = false, length = 300)
    private String design;

    @Column(name = "metal_issued", nullable = false, precision = 12, scale = 3)
    private BigDecimal metalIssued = BigDecimal.ZERO;

    @Column(name = "metal_received", nullable = false, precision = 12, scale = 3)
    private BigDecimal metalReceived = BigDecimal.ZERO;

    @Column(name = "remaining_metal", nullable = false, precision = 12, scale = 3)
    private BigDecimal remainingMetal = BigDecimal.ZERO;

    @Column(name = "due_date")
    private LocalDate dueDate;

    @Column(nullable = false, length = 30)
    private String status = "Issued";

    @Column(name = "idempotency_key", length = 100)
    private String idempotencyKey;

    @Column(name = "created_by")
    private Long createdBy;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt = Instant.now();

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt = Instant.now();
}
