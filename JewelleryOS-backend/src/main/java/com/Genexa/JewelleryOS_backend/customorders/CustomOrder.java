package com.Genexa.JewelleryOS_backend.customorders;

import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity
@Table(name = "custom_orders")
@Getter
@Setter
@NoArgsConstructor
public class CustomOrder {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "organization_id", nullable = false)
    private Long organizationId;

    @Column(name = "branch_id", nullable = false)
    private Long branchId;

    @Column(name = "order_number", nullable = false, length = 40)
    private String orderNumber;

    @Column(name = "customer_id")
    private Long customerId;

    @Column(name = "customer_name", nullable = false, length = 150)
    private String customerName;

    @Column(name = "design_and_metal", nullable = false, length = 300)
    private String designAndMetal;

    @Column(name = "quoted_price", nullable = false, precision = 14, scale = 2)
    private BigDecimal quotedPrice = BigDecimal.ZERO;

    @Column(name = "advance_received", nullable = false, precision = 14, scale = 2)
    private BigDecimal advanceReceived = BigDecimal.ZERO;

    @Column(name = "balance_amount", nullable = false, precision = 14, scale = 2)
    private BigDecimal balanceAmount = BigDecimal.ZERO;

    @Column(name = "promised_date")
    private LocalDate promisedDate;

    @Column(nullable = false, length = 30)
    private String status = "Quoted";

    @Enumerated(EnumType.STRING)
    @Column(name = "order_source", nullable = false, length = 20)
    private OrderSource orderSource = OrderSource.OFFLINE;

    @Column(name = "external_order_id", length = 100)
    private String externalOrderId;

    @Column(name = "idempotency_key", length = 100)
    private String idempotencyKey;

    @Column(name = "created_by")
    private Long createdBy;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt = Instant.now();

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt = Instant.now();
}
