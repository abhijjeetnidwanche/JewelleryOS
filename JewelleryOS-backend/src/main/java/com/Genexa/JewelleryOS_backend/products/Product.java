package com.Genexa.JewelleryOS_backend.products;

import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.Instant;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity
@Table(name = "products")
@Getter
@Setter
@NoArgsConstructor
public class Product {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "organization_id", nullable = false)
    private Long organizationId;

    @Column(name = "branch_id", nullable = false)
    private Long branchId;

    @Column(nullable = false, length = 60)
    private String sku;

    @Column(length = 80)
    private String barcode;

    @Column(nullable = false, length = 180)
    private String name;

    @Column(length = 80)
    private String category;

    @Column(length = 120)
    private String collection;

    @Column(columnDefinition = "TEXT")
    private String description;

    @Column(length = 200)
    private String material;

    @Column(length = 200)
    private String gemstone;

    @Column(name = "measurements_json", nullable = false, columnDefinition = "TEXT")
    private String measurementsJson = "[]";

    @Column(length = 200)
    private String color;

    @Column(name = "product_details_description", columnDefinition = "TEXT")
    private String productDetailsDescription;

    @Column(name = "highlights_json", nullable = false, columnDefinition = "TEXT")
    private String highlightsJson = "[]";

    @Column(name = "selling_price", precision = 14, scale = 2)
    private BigDecimal sellingPrice;

    @Column(name = "compare_price", precision = 14, scale = 2)
    private BigDecimal comparePrice;

    @Column(nullable = false, length = 30)
    private String availability = "In Stock";

    @Column(name = "restock_date", length = 20)
    private String restockDate;

    @Column(length = 500)
    private String tags;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private ProductStatus status = ProductStatus.PUBLISHED;

    @Column(name = "metal_type", nullable = false, length = 20)
    private String metalType;

    @Column(name = "purity_code", nullable = false, length = 20)
    private String purityCode;

    @Column(name = "gross_weight", nullable = false, precision = 12, scale = 3)
    private BigDecimal grossWeight;

    @Column(name = "stone_weight", nullable = false, precision = 12, scale = 3)
    private BigDecimal stoneWeight = BigDecimal.ZERO;

    @Column(name = "net_weight", nullable = false, precision = 12, scale = 3)
    private BigDecimal netWeight;

    @Column(name = "available_qty", nullable = false)
    private Integer availableQty = 0;

    @Column(name = "reorder_level", nullable = false)
    private Integer reorderLevel = 1;

    @Column(name = "making_charge_per_gram", nullable = false, precision = 12, scale = 2)
    private BigDecimal makingChargePerGram = BigDecimal.ZERO;

    @Column(name = "wastage_percent", nullable = false, precision = 6, scale = 2)
    private BigDecimal wastagePercent = BigDecimal.ZERO;

    @Column(name = "stone_charges", nullable = false, precision = 12, scale = 2)
    private BigDecimal stoneCharges = BigDecimal.ZERO;

    @Column(name = "additional_charges", nullable = false, precision = 12, scale = 2)
    private BigDecimal additionalCharges = BigDecimal.ZERO;

    @Column(name = "cost_price", nullable = false, precision = 14, scale = 2)
    private BigDecimal costPrice = BigDecimal.ZERO;

    @Column(name = "tax_rate_percent", precision = 5, scale = 2)
    private BigDecimal taxRatePercent;

    @Column(name = "hsn_code", length = 20)
    private String hsnCode = "7113";

    @Column(name = "firqui_product_id", length = 100)
    private String firquiProductId;

    @Enumerated(EnumType.STRING)
    @Column(name = "firqui_sync_status", nullable = false, length = 20)
    private FirquiSyncStatus firquiSyncStatus = FirquiSyncStatus.DRAFT;

    @Column(name = "firqui_last_synced_at")
    private Instant firquiLastSyncedAt;

    @Column(name = "firqui_last_error", columnDefinition = "TEXT")
    private String firquiLastError;

    @Column(name = "firqui_sync_attempts", nullable = false)
    private Integer firquiSyncAttempts = 0;

    @Column(nullable = false)
    private boolean active = true;

    @Column(name = "archived_at")
    private Instant archivedAt;

    @Version
    @Column(nullable = false)
    private Long version = 0L;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt = Instant.now();

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt = Instant.now();
}
