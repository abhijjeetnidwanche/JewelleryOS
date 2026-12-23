package com.Genexa.JewelleryOS_backend.goldrates;

import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity
@Table(name = "gold_rates")
@Getter
@Setter
@NoArgsConstructor
public class GoldRate {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "organization_id", nullable = false)
    private Long organizationId;

    @Column(name = "metal_type", nullable = false, length = 20)
    private String metalType;

    @Column(name = "purity_code", nullable = false, length = 20)
    private String purityCode;

    @Column(name = "touch_per_mille", nullable = false)
    private Integer touchPerMille;

    @Column(name = "rate_per_gram", nullable = false, precision = 12, scale = 2)
    private BigDecimal ratePerGram;

    @Column(name = "effective_date", nullable = false)
    private LocalDate effectiveDate;

    @Column(name = "is_current", nullable = false)
    private boolean current = true;

    @Column(name = "updated_by")
    private Long updatedBy;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt = Instant.now();
}
