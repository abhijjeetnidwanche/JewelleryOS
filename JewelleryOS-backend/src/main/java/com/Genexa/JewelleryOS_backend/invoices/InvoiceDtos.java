package com.Genexa.JewelleryOS_backend.invoices;

import com.Genexa.JewelleryOS_backend.exchanges.ExchangeDtos.OldGoldExchangeDto;
import com.Genexa.JewelleryOS_backend.payments.PaymentDtos.PaymentDto;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

public final class InvoiceDtos {
    private InvoiceDtos() {}

    public record InvoiceItemDto(
        Long id,
        Long productId,
        String sku,
        String barcode,
        String productName,
        String category,
        String metalType,
        String purityCode,
        String hsnCode,
        Integer quantity,
        BigDecimal grossWeight,
        BigDecimal stoneWeight,
        BigDecimal netWeight,
        BigDecimal goldRate,
        BigDecimal metalAmount,
        BigDecimal makingChargePerGram,
        BigDecimal makingAmount,
        BigDecimal wastagePercent,
        BigDecimal wastageAmount,
        BigDecimal stoneCharges,
        BigDecimal additionalCharges,
        BigDecimal unitSubtotal,
        BigDecimal discountPercent,
        BigDecimal discountAmount,
        BigDecimal taxableAmount,
        BigDecimal gstPercent,
        BigDecimal gstAmount,
        BigDecimal roundOff,
        BigDecimal unitTotal,
        BigDecimal lineTotal
    ) {
        public static InvoiceItemDto from(InvoiceItem item) {
            return new InvoiceItemDto(
                item.getId(),
                item.getProductId(),
                item.getSku(),
                item.getBarcode(),
                item.getProductName(),
                item.getCategory(),
                item.getMetalType(),
                item.getPurityCode(),
                item.getHsnCode(),
                item.getQuantity(),
                item.getGrossWeight(),
                item.getStoneWeight(),
                item.getNetWeight(),
                item.getGoldRate(),
                item.getMetalAmount(),
                item.getMakingChargePerGram(),
                item.getMakingAmount(),
                item.getWastagePercent(),
                item.getWastageAmount(),
                item.getStoneCharges(),
                item.getAdditionalCharges(),
                item.getUnitSubtotal(),
                item.getDiscountPercent(),
                item.getDiscountAmount(),
                item.getTaxableAmount(),
                item.getGstPercent(),
                item.getGstAmount(),
                item.getRoundOff(),
                item.getUnitTotal(),
                item.getLineTotal()
            );
        }
    }

    public record InvoiceDto(
        Long id,
        Long saleId,
        Long customerId,
        String invoiceNumber,
        Instant issuedAt,
        String businessName,
        String businessGstin,
        String businessAddress,
        String businessPhone,
        String businessEmail,
        String businessLogoUrl,
        String branchName,
        String branchAddress,
        String customerName,
        String customerMobile,
        String customerAddress,
        String customerGstin,
        BigDecimal subtotal,
        BigDecimal discountPercent,
        BigDecimal discountAmount,
        BigDecimal oldGoldAmount,
        BigDecimal taxableAmount,
        BigDecimal cgstAmount,
        BigDecimal sgstAmount,
        BigDecimal igstAmount,
        BigDecimal gstAmount,
        BigDecimal additionalCharges,
        BigDecimal roundOff,
        BigDecimal invoiceTotal,
        BigDecimal netPayable,
        BigDecimal amountReceived,
        BigDecimal balanceDue,
        String paymentStatus,
        String amountInWords,
        String termsAndConditions,
        List<InvoiceItemDto> items,
        List<PaymentDto> payments,
        OldGoldExchangeDto oldGoldExchange
    ) {}
}
