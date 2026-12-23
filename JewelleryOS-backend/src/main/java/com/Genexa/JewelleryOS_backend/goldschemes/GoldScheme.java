package com.Genexa.JewelleryOS_backend.goldschemes;

import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.Instant;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity
@Table(name = "gold_schemes")
@Getter
@Setter
@NoArgsConstructor
public class GoldScheme {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "organization_id", nullable = false)
    private Long organizationId;

    @Column(name = "branch_id", nullable = false)
    private Long branchId;

    @Column(name = "scheme_number", nullable = false, length = 40)
    private String schemeNumber;

    @Column(name = "customer_id")
    private Long customerId;

    @Column(name = "customer_name", nullable = false, length = 150)
    private String customerName;

    @Column(name = "plan_name", nullable = false, length = 200)
    private String planName;

    @Column(name = "monthly_instalment", nullable = false, precision = 14, scale = 2)
    private BigDecimal monthlyInstalment = BigDecimal.ZERO;

    @Column(name = "instalments_paid", nullable = false)
    private Integer instalmentsPaid = 0;

    @Column(name = "total_instalments", nullable = false)
    private Integer totalInstalments = 1;

    @Column(name = "remaining_instalments", nullable = false)
    private Integer remainingInstalments = 1;

    @Column(name = "total_scheme_amount", nullable = false, precision = 16, scale = 2)
    private BigDecimal totalSchemeAmount = BigDecimal.ZERO;

    @Column(name = "total_paid_amount", nullable = false, precision = 16, scale = 2)
    private BigDecimal totalPaidAmount = BigDecimal.ZERO;

    @Column(name = "remaining_balance", nullable = false, precision = 16, scale = 2)
    private BigDecimal remainingBalance = BigDecimal.ZERO;

    @Column(nullable = false, length = 30)
    private String status = "Active";

    @Column(name = "idempotency_key", length = 100)
    private String idempotencyKey;

    @Column(name = "created_by")
    private Long createdBy;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt = Instant.now();

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt = Instant.now();
}
