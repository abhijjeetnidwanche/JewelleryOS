package com.Genexa.JewelleryOS_backend.exchanges;

import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.Instant;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity
@Table(name = "old_gold_exchanges")
@Getter
@Setter
@NoArgsConstructor
public class OldGoldExchange {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "organization_id", nullable = false)
    private Long organizationId;

    @Column(name = "branch_id", nullable = false)
    private Long branchId;

    @Column(name = "sale_id")
    private Long saleId;

    @Column(name = "invoice_id")
    private Long invoiceId;

    @Column(name = "customer_id")
    private Long customerId;

    @Column(name = "gross_weight", nullable = false, precision = 12, scale = 3)
    private BigDecimal grossWeight;

    @Column(name = "stone_weight", nullable = false, precision = 12, scale = 3)
    private BigDecimal stoneWeight = BigDecimal.ZERO;

    @Column(name = "net_gold_weight", nullable = false, precision = 12, scale = 3)
    private BigDecimal netGoldWeight;

    @Column(name = "purity_touch", nullable = false)
    private Integer purityTouch;

    @Column(name = "purity_label", length = 30)
    private String purityLabel;

    @Column(name = "testing_result", length = 150)
    private String testingResult;

    @Column(name = "fine_weight", nullable = false, precision = 12, scale = 3)
    private BigDecimal fineWeight;

    @Column(name = "applicable_gold_rate", nullable = false, precision = 12, scale = 2)
    private BigDecimal applicableGoldRate;

    @Column(name = "gross_exchange_value", nullable = false, precision = 14, scale = 2)
    private BigDecimal grossExchangeValue;

    @Column(name = "deduction_percent", nullable = false, precision = 6, scale = 2)
    private BigDecimal deductionPercent = BigDecimal.ZERO;

    @Column(name = "deduction_amount", nullable = false, precision = 14, scale = 2)
    private BigDecimal deductionAmount = BigDecimal.ZERO;

    @Column(name = "final_exchange_amount", nullable = false, precision = 14, scale = 2)
    private BigDecimal finalExchangeAmount;

    @Column(columnDefinition = "TEXT")
    private String notes;

    @Column(name = "created_by")
    private Long createdBy;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt = Instant.now();
}
