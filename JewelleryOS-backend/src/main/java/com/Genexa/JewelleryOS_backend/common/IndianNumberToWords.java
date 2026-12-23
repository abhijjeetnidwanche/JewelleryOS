package com.Genexa.JewelleryOS_backend.common;

import java.math.BigDecimal;
import java.math.RoundingMode;

/**
 * Converts INR monetary amounts to Indian numbering system words (Lakhs / Crores) for tax invoices.
 */
public final class IndianNumberToWords {
    private static final String[] UNITS = {
        "", "One", "Two", "Three", "Four", "Five", "Six", "Seven", "Eight", "Nine", "Ten",
        "Eleven", "Twelve", "Thirteen", "Fourteen", "Fifteen", "Sixteen", "Seventeen", "Eighteen", "Nineteen"
    };
    private static final String[] TENS = {
        "", "", "Twenty", "Thirty", "Forty", "Fifty", "Sixty", "Seventy", "Eighty", "Ninety"
    };

    private IndianNumberToWords() {}

    public static String convert(BigDecimal amount) {
        if (amount == null) {
            return "Rupees Zero Only";
        }
        BigDecimal normalized = amount.setScale(2, RoundingMode.HALF_UP);
        boolean negative = normalized.signum() < 0;
        normalized = normalized.abs();

        long rupees = normalized.longValue();
        int paise = normalized.remainder(BigDecimal.ONE).movePointRight(2).intValue();

        StringBuilder sb = new StringBuilder();
        if (negative) {
            sb.append("Minus ");
        }
        sb.append("Rupees ");
        sb.append(rupees == 0 ? "Zero" : convertNumber(rupees));
        if (paise > 0) {
            sb.append(" and ").append(convertNumber(paise)).append(" Paise");
        }
        sb.append(" Only");
        return sb.toString().replaceAll("\\s+", " ").trim();
    }

    private static String convertNumber(long n) {
        if (n < 20) {
            return UNITS[(int) n];
        }
        if (n < 100) {
            return TENS[(int) (n / 10)] + (n % 10 != 0 ? " " + UNITS[(int) (n % 10)] : "");
        }
        if (n < 1000) {
            return UNITS[(int) (n / 100)] + " Hundred" + (n % 100 != 0 ? " " + convertNumber(n % 100) : "");
        }
        if (n < 100000) {
            return convertNumber(n / 1000) + " Thousand" + (n % 1000 != 0 ? " " + convertNumber(n % 1000) : "");
        }
        if (n < 10000000) {
            return convertNumber(n / 100000) + " Lakh" + (n % 100000 != 0 ? " " + convertNumber(n % 100000) : "");
        }
        return convertNumber(n / 10000000) + " Crore" + (n % 10000000 != 0 ? " " + convertNumber(n % 10000000) : "");
    }
}
