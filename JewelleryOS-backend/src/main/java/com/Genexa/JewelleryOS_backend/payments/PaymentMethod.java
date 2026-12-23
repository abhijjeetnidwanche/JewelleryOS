package com.Genexa.JewelleryOS_backend.payments;

import com.Genexa.JewelleryOS_backend.common.BusinessException;
import java.util.Locale;

public enum PaymentMethod {
    CASH,
    UPI,
    CARD,
    BANK_TRANSFER,
    OTHER;

    public static PaymentMethod fromString(String value) {
        if (value == null || value.isBlank()) {
            return CASH;
        }
        String normalized = value.trim().toUpperCase(Locale.ROOT).replace(' ', '_').replace('-', '_');
        return switch (normalized) {
            case "CASH" -> CASH;
            case "UPI" -> UPI;
            case "CARD" -> CARD;
            case "BANK_TRANSFER", "BANK", "NEFT", "RTGS", "IMPS" -> BANK_TRANSFER;
            case "OTHER", "CHEQUE" -> OTHER;
            default -> throw new BusinessException("Unsupported payment method: " + value);
        };
    }
}
