package com.Genexa.JewelleryOS_backend.inventory;

import java.math.BigDecimal;

public record ProductDto(
    Long id,
    String sku,
    String barcode,
    String name,
    String category,
    String metalType,
    String purityCode,
    BigDecimal grossWeight,
    BigDecimal stoneWeight,
    BigDecimal netWeight,
    Integer availableQty,
    Integer reorderLevel,
    BigDecimal goldRate,
    BigDecimal makingChargePerGram,
    BigDecimal wastagePercent,
    BigDecimal stoneCharges,
    BigDecimal additionalCharges,
    BigDecimal applicableTaxPercent,
    BigDecimal metalAmount,
    BigDecimal makingAmount,
    BigDecimal wastageAmount,
    BigDecimal unitSubtotal,
    BigDecimal taxAmount,
    BigDecimal roundOff,
    BigDecimal sellingPrice,
    String hsnCode
) {}
