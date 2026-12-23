package com.Genexa.JewelleryOS_backend.customers;

import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.Instant;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity
@Table(name = "customers")
@Getter
@Setter
@NoArgsConstructor
public class Customer {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "organization_id", nullable = false)
    private Long organizationId;

    @Column(name = "branch_id")
    private Long branchId;

    @Column(nullable = false, length = 150)
    private String name;

    @Column(length = 20)
    private String mobile;

    @Column(length = 120)
    private String email;

    @Column(columnDefinition = "TEXT")
    private String address;

    @Column(length = 20)
    private String gstin;

    @Column(nullable = false, precision = 14, scale = 2)
    private BigDecimal balance = BigDecimal.ZERO;

    @Column(name = "total_spent", nullable = false, precision = 14, scale = 2)
    private BigDecimal totalSpent = BigDecimal.ZERO;

    @Column(name = "is_walk_in", nullable = false)
    private boolean walkIn = false;

    @Enumerated(EnumType.STRING)
    @Column(name = "customer_source", nullable = false, length = 20)
    private CustomerSource customerSource = CustomerSource.OFFLINE;

    @Column(name = "external_source", length = 30)
    private String externalSource;

    @Column(name = "external_customer_id", length = 100)
    private String externalCustomerId;

    @Column(nullable = false)
    private boolean active = true;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt = Instant.now();

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt = Instant.now();
}
