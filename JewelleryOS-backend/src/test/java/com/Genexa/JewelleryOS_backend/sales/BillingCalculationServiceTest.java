package com.Genexa.JewelleryOS_backend.sales;

import static org.junit.jupiter.api.Assertions.*;

import com.Genexa.JewelleryOS_backend.common.BusinessException;
import com.Genexa.JewelleryOS_backend.products.Product;
import com.Genexa.JewelleryOS_backend.sales.BillingCalculationService.LineCalculation;
import com.Genexa.JewelleryOS_backend.sales.BillingCalculationService.OldGoldCalculation;
import java.math.BigDecimal;
import org.junit.jupiter.api.Test;

class BillingCalculationServiceTest {

    private final BillingCalculationService service = new BillingCalculationService();

    private Product sampleNecklace() {
        Product p = new Product();
        p.setSku("NK-001");
        p.setName("Temple necklace");
        p.setMetalType("GOLD");
        p.setPurityCode("22K");
        p.setGrossWeight(new BigDecimal("18.500"));
        p.setStoneWeight(new BigDecimal("2.000"));
        p.setNetWeight(new BigDecimal("16.500"));
        p.setMakingChargePerGram(new BigDecimal("500.00"));
        p.setWastagePercent(new BigDecimal("3.00"));
        p.setStoneCharges(new BigDecimal("25000.00"));
        p.setAdditionalCharges(BigDecimal.ZERO);
        return p;
    }

    @Test
    void calculatesLineMatchingFrontendFormulaAndRounding() {
        // net = 16.500 g, rate = 7000 -> metal = 115500.00
        // making = 16.500 * 500 = 8250.00
        // wastage = 115500 * 3% = 3465.00
        // stone = 25000.00
        // subtotal = 152215.00
        // discount 0% -> taxable = 152215.00
        // gst 3% = 4566.45
        // raw = 156781.45 -> rounded to nearest rupee = 156781.00 (roundOff = -0.45)
        LineCalculation calc = service.calculateLine(
            sampleNecklace(),
            new BigDecimal("7000.00"),
            BigDecimal.ZERO,
            new BigDecimal("3.00"),
            1
        );

        assertEquals(new BigDecimal("16.500"), calc.netWeight());
        assertEquals(new BigDecimal("115500.00"), calc.metalAmount());
        assertEquals(new BigDecimal("8250.00"), calc.makingAmount());
        assertEquals(new BigDecimal("3465.00"), calc.wastageAmount());
        assertEquals(new BigDecimal("152215.00"), calc.unitSubtotal());
        assertEquals(new BigDecimal("4566.45"), calc.unitGst());
        assertEquals(new BigDecimal("-0.45"), calc.unitRoundOff());
        assertEquals(new BigDecimal("156781.00"), calc.unitTotal());
        assertEquals(new BigDecimal("156781.00"), calc.lineTotal());
    }

    @Test
    void calculatesDiscountAndMultiQuantityCorrectly() {
        LineCalculation calc = service.calculateLine(
            sampleNecklace(),
            new BigDecimal("7000.00"),
            new BigDecimal("5.00"),
            new BigDecimal("3.00"),
            2
        );
        // subtotal = 152215.00; 5% disc = 7610.75; taxable = 144604.25; 3% gst = 4338.13; raw = 148942.38 -> 148942.00
        assertEquals(new BigDecimal("7610.75"), calc.unitDiscount());
        assertEquals(new BigDecimal("144604.25"), calc.unitTaxable());
        assertEquals(new BigDecimal("4338.13"), calc.unitGst());
        assertEquals(new BigDecimal("148942.00"), calc.unitTotal());
        assertEquals(new BigDecimal("297884.00"), calc.lineTotal());
    }

    @Test
    void calculatesOldGoldExchangeAccurately() {
        // gross = 10.000, deduction = 0.500 -> net = 9.500
        // touch = 916 -> fine = 9.500 * 916 / 1000 = 8.702
        // 24K rate = 7640 -> grossVal = 8.702 * 7640 = 66483.28
        // refining 2% -> ded = 1329.67 -> final = 65153.61
        OldGoldCalculation og = service.calculateOldGold(
            new BigDecimal("10.000"),
            new BigDecimal("0.500"),
            916,
            new BigDecimal("2.00"),
            new BigDecimal("7640.00")
        );

        assertEquals(new BigDecimal("9.500"), og.netGoldWeight());
        assertEquals(new BigDecimal("8.702"), og.fineWeight());
        assertEquals(new BigDecimal("66483.28"), og.grossExchangeValue());
        assertEquals(new BigDecimal("1329.67"), og.deductionAmount());
        assertEquals(new BigDecimal("65153.61"), og.finalExchangeAmount());
    }

    @Test
    void rejectsInvalidDiscountsAndWeights() {
        Product p = sampleNecklace();
        assertThrows(BusinessException.class, () ->
            service.calculateLine(p, new BigDecimal("7000"), new BigDecimal("-1"), new BigDecimal("3"), 1));
        assertThrows(BusinessException.class, () ->
            service.calculateLine(p, new BigDecimal("7000"), new BigDecimal("101"), new BigDecimal("3"), 1));
        assertThrows(BusinessException.class, () ->
            service.calculateLine(p, new BigDecimal("7000"), BigDecimal.ZERO, new BigDecimal("3"), 0));
        assertThrows(BusinessException.class, () ->
            service.calculateOldGold(new BigDecimal("5"), new BigDecimal("6"), 916, BigDecimal.ZERO, new BigDecimal("7640")));
    }
}
