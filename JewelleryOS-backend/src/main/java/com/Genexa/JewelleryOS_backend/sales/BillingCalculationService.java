package com.Genexa.JewelleryOS_backend.sales;

import com.Genexa.JewelleryOS_backend.common.BusinessException;
import com.Genexa.JewelleryOS_backend.products.Product;
import java.math.BigDecimal;
import java.math.RoundingMode;
import org.springframework.stereotype.Service;

/**
 * Authoritative jewellery billing calculation engine using BigDecimal exclusively.
 *
 * <p>Rounding rules (matching JewelleryOS billing specification):
 * <ul>
 *   <li>Weights (grams): 3 decimal places, {@link RoundingMode#HALF_UP}.</li>
 *   <li>Monetary intermediate values (INR): 2 decimal places (paise), {@link RoundingMode#HALF_UP}.</li>
 *   <li>Unit selling price after GST: rounded to nearest whole Rupee (scale 0 {@link RoundingMode#HALF_UP}),
 *       with exact {@code roundOff = unitTotal - unitRaw} preserved on every line item.</li>
 * </ul>
 */
@Service
public class BillingCalculationService {

    private static final BigDecimal ONE_HUNDRED = new BigDecimal("100");
    private static final BigDecimal ONE_THOUSAND = new BigDecimal("1000");

    public record LineCalculation(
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
        BigDecimal unitDiscount,
        BigDecimal unitTaxable,
        BigDecimal gstPercent,
        BigDecimal unitGst,
        BigDecimal unitRoundOff,
        BigDecimal unitTotal,
        int quantity,
        BigDecimal lineSubtotal,
        BigDecimal lineDiscount,
        BigDecimal lineTaxable,
        BigDecimal lineGst,
        BigDecimal lineRoundOff,
        BigDecimal lineTotal
    ) {}

    public record OldGoldCalculation(
        BigDecimal grossWeight,
        BigDecimal stoneWeight,
        BigDecimal netGoldWeight,
        int purityTouch,
        BigDecimal fineWeight,
        BigDecimal applicableGoldRate,
        BigDecimal grossExchangeValue,
        BigDecimal deductionPercent,
        BigDecimal deductionAmount,
        BigDecimal finalExchangeAmount
    ) {}

    public LineCalculation calculateLine(
        Product product,
        BigDecimal goldRate,
        BigDecimal discountPercent,
        BigDecimal effectiveGstPercent,
        int quantity
    ) {
        if (quantity < 1) {
            throw new BusinessException("Quantity must be at least 1 for SKU " + product.getSku());
        }
        BigDecimal discPct = normalizePercent(discountPercent, "Discount percentage");
        BigDecimal gstPct = normalizePercent(effectiveGstPercent, "GST percentage");
        BigDecimal rate = nonNegative(goldRate, "Gold rate").setScale(2, RoundingMode.HALF_UP);

        BigDecimal gross = nonNegative(product.getGrossWeight(), "Gross weight").setScale(3, RoundingMode.HALF_UP);
        BigDecimal stoneWt = nonNegative(product.getStoneWeight(), "Stone weight").setScale(3, RoundingMode.HALF_UP);
        if (stoneWt.compareTo(gross) > 0) {
            throw new BusinessException("Stone weight cannot exceed gross weight for SKU " + product.getSku());
        }
        BigDecimal netWt = gross.subtract(stoneWt).setScale(3, RoundingMode.HALF_UP);

        BigDecimal metalAmount = netWt.multiply(rate).setScale(2, RoundingMode.HALF_UP);
        BigDecimal mkPerGram = nonNegative(product.getMakingChargePerGram(), "Making charges").setScale(2, RoundingMode.HALF_UP);
        BigDecimal makingAmount = netWt.multiply(mkPerGram).setScale(2, RoundingMode.HALF_UP);

        BigDecimal wastPct = nonNegative(product.getWastagePercent(), "Wastage percentage").setScale(2, RoundingMode.HALF_UP);
        BigDecimal wastageAmount = metalAmount.multiply(wastPct).divide(ONE_HUNDRED, 2, RoundingMode.HALF_UP);

        BigDecimal stoneCharges = nonNegative(product.getStoneCharges(), "Stone charges").setScale(2, RoundingMode.HALF_UP);
        BigDecimal addCharges = nonNegative(product.getAdditionalCharges(), "Additional charges").setScale(2, RoundingMode.HALF_UP);

        BigDecimal unitSubtotal = metalAmount
            .add(makingAmount)
            .add(wastageAmount)
            .add(stoneCharges)
            .add(addCharges)
            .setScale(2, RoundingMode.HALF_UP);

        BigDecimal unitDiscount = unitSubtotal.multiply(discPct).divide(ONE_HUNDRED, 2, RoundingMode.HALF_UP);
        BigDecimal unitTaxable = unitSubtotal.subtract(unitDiscount).setScale(2, RoundingMode.HALF_UP);
        BigDecimal unitGst = unitTaxable.multiply(gstPct).divide(ONE_HUNDRED, 2, RoundingMode.HALF_UP);
        BigDecimal unitRaw = unitTaxable.add(unitGst).setScale(2, RoundingMode.HALF_UP);
        BigDecimal unitTotal = unitRaw.setScale(0, RoundingMode.HALF_UP).setScale(2, RoundingMode.UNNECESSARY);
        BigDecimal unitRoundOff = unitTotal.subtract(unitRaw).setScale(2, RoundingMode.HALF_UP);

        BigDecimal qtyBd = BigDecimal.valueOf(quantity);
        return new LineCalculation(
            gross,
            stoneWt,
            netWt,
            rate,
            metalAmount,
            mkPerGram,
            makingAmount,
            wastPct,
            wastageAmount,
            stoneCharges,
            addCharges,
            unitSubtotal,
            discPct,
            unitDiscount,
            unitTaxable,
            gstPct,
            unitGst,
            unitRoundOff,
            unitTotal,
            quantity,
            unitSubtotal.multiply(qtyBd).setScale(2, RoundingMode.HALF_UP),
            unitDiscount.multiply(qtyBd).setScale(2, RoundingMode.HALF_UP),
            unitTaxable.multiply(qtyBd).setScale(2, RoundingMode.HALF_UP),
            unitGst.multiply(qtyBd).setScale(2, RoundingMode.HALF_UP),
            unitRoundOff.multiply(qtyBd).setScale(2, RoundingMode.HALF_UP),
            unitTotal.multiply(qtyBd).setScale(2, RoundingMode.HALF_UP)
        );
    }

    public OldGoldCalculation calculateOldGold(
        BigDecimal grossWeight,
        BigDecimal stoneWeight,
        int purityTouch,
        BigDecimal deductionPercent,
        BigDecimal rate24K
    ) {
        if (grossWeight == null || grossWeight.compareTo(BigDecimal.ZERO) <= 0) {
            throw new BusinessException("Old gold gross weight must be greater than 0");
        }
        BigDecimal gross = grossWeight.setScale(3, RoundingMode.HALF_UP);
        BigDecimal stone = (stoneWeight == null ? BigDecimal.ZERO : stoneWeight).setScale(3, RoundingMode.HALF_UP);
        if (stone.compareTo(BigDecimal.ZERO) < 0 || stone.compareTo(gross) > 0) {
            throw new BusinessException("Old gold stone/deduction weight must be between 0 and gross weight");
        }
        if (purityTouch <= 0 || purityTouch > 1000) {
            throw new BusinessException("Old gold purity touch must be between 1 and 1000");
        }
        BigDecimal dedPct = normalizePercent(deductionPercent, "Old gold deduction/refining percentage");
        BigDecimal applicableRate = nonNegative(rate24K, "24K gold rate").setScale(2, RoundingMode.HALF_UP);

        BigDecimal netGoldWeight = gross.subtract(stone).setScale(3, RoundingMode.HALF_UP);
        BigDecimal fineWeight = netGoldWeight.multiply(BigDecimal.valueOf(purityTouch))
            .divide(ONE_THOUSAND, 3, RoundingMode.HALF_UP);
        BigDecimal grossExchangeValue = fineWeight.multiply(applicableRate).setScale(2, RoundingMode.HALF_UP);
        BigDecimal deductionAmount = grossExchangeValue.multiply(dedPct).divide(ONE_HUNDRED, 2, RoundingMode.HALF_UP);
        BigDecimal finalExchangeAmount = grossExchangeValue.subtract(deductionAmount)
            .max(BigDecimal.ZERO)
            .setScale(2, RoundingMode.HALF_UP);

        return new OldGoldCalculation(
            gross,
            stone,
            netGoldWeight,
            purityTouch,
            fineWeight,
            applicableRate,
            grossExchangeValue,
            dedPct,
            deductionAmount,
            finalExchangeAmount
        );
    }

    private BigDecimal normalizePercent(BigDecimal value, String label) {
        BigDecimal pct = value == null ? BigDecimal.ZERO : value;
        if (pct.compareTo(BigDecimal.ZERO) < 0 || pct.compareTo(ONE_HUNDRED) > 0) {
            throw new BusinessException(label + " must be between 0 and 100");
        }
        return pct.setScale(2, RoundingMode.HALF_UP);
    }

    private BigDecimal nonNegative(BigDecimal value, String label) {
        BigDecimal v = value == null ? BigDecimal.ZERO : value;
        if (v.compareTo(BigDecimal.ZERO) < 0) {
            throw new BusinessException(label + " cannot be negative");
        }
        return v;
    }
}
