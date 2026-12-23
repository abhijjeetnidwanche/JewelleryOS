package com.Genexa.JewelleryOS_backend.customers;

import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.Instant;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity
@Table(name = "customer_external_orders")
@Getter
@Setter
@NoArgsConstructor
public class CustomerExternalOrder {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "organization_id", nullable = false)
    private Long organizationId;

    @Column(name = "customer_id", nullable = false)
    private Long customerId;

    @Column(name = "external_source", nullable = false, length = 30)
    private String externalSource = "FIRQUI";

    @Column(name = "external_order_id", nullable = false, length = 100)
    private String externalOrderId;

    @Column(name = "external_order_number", length = 100)
    private String externalOrderNumber;

    @Column(name = "external_customer_id", length = 100)
    private String externalCustomerId;

    @Column(name = "order_status", length = 40)
    private String orderStatus;

    @Column(name = "order_total", precision = 14, scale = 2)
    private BigDecimal orderTotal;

    @Column(name = "ordered_at")
    private Instant orderedAt;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt = Instant.now();

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt = Instant.now();
}
