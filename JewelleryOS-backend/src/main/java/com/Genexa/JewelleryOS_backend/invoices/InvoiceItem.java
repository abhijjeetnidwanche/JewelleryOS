package com.Genexa.JewelleryOS_backend.invoices;

import jakarta.persistence.*;
import java.math.BigDecimal;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity
@Table(name = "invoice_items")
@Getter
@Setter
@NoArgsConstructor
public class InvoiceItem {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "invoice_id", nullable = false)
    private Invoice invoice;

    @Column(name = "product_id", nullable = false)
    private Long productId;

    @Column(nullable = false, length = 60)
    private String sku;

    @Column(length = 80)
    private String barcode;

    @Column(name = "product_name", nullable = false, length = 180)
    private String productName;

    @Column(length = 80)
    private String category;

    @Column(name = "metal_type", nullable = false, length = 20)
    private String metalType;

    @Column(name = "purity_code", nullable = false, length = 20)
    private String purityCode;

    @Column(name = "hsn_code", length = 20)
    private String hsnCode;

    @Column(nullable = false)
    private Integer quantity;

    @Column(name = "gross_weight", nullable = false, precision = 12, scale = 3)
    private BigDecimal grossWeight;

    @Column(name = "stone_weight", nullable = false, precision = 12, scale = 3)
    private BigDecimal stoneWeight;

    @Column(name = "net_weight", nullable = false, precision = 12, scale = 3)
    private BigDecimal netWeight;

    @Column(name = "gold_rate", nullable = false, precision = 12, scale = 2)
    private BigDecimal goldRate;

    @Column(name = "metal_amount", nullable = false, precision = 14, scale = 2)
    private BigDecimal metalAmount;

    @Column(name = "making_charge_per_gram", nullable = false, precision = 12, scale = 2)
    private BigDecimal makingChargePerGram;

    @Column(name = "making_amount", nullable = false, precision = 14, scale = 2)
    private BigDecimal makingAmount;

    @Column(name = "wastage_percent", nullable = false, precision = 6, scale = 2)
    private BigDecimal wastagePercent;

    @Column(name = "wastage_amount", nullable = false, precision = 14, scale = 2)
    private BigDecimal wastageAmount;

    @Column(name = "stone_charges", nullable = false, precision = 14, scale = 2)
    private BigDecimal stoneCharges;

    @Column(name = "additional_charges", nullable = false, precision = 14, scale = 2)
    private BigDecimal additionalCharges = BigDecimal.ZERO;

    @Column(name = "unit_subtotal", nullable = false, precision = 14, scale = 2)
    private BigDecimal unitSubtotal;

    @Column(name = "discount_percent", nullable = false, precision = 6, scale = 2)
    private BigDecimal discountPercent;

    @Column(name = "discount_amount", nullable = false, precision = 14, scale = 2)
    private BigDecimal discountAmount;

    @Column(name = "taxable_amount", nullable = false, precision = 14, scale = 2)
    private BigDecimal taxableAmount;

    @Column(name = "gst_percent", nullable = false, precision = 5, scale = 2)
    private BigDecimal gstPercent;

    @Column(name = "gst_amount", nullable = false, precision = 14, scale = 2)
    private BigDecimal gstAmount;

    @Column(name = "round_off", nullable = false, precision = 10, scale = 2)
    private BigDecimal roundOff = BigDecimal.ZERO;

    @Column(name = "unit_total", nullable = false, precision = 14, scale = 2)
    private BigDecimal unitTotal;

    @Column(name = "line_total", nullable = false, precision = 14, scale = 2)
    private BigDecimal lineTotal;
}
