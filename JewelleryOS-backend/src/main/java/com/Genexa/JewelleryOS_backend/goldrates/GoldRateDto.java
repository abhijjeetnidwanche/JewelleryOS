package com.Genexa.JewelleryOS_backend.goldrates;

import java.math.BigDecimal;
import java.time.LocalDate;

public record GoldRateDto(
    Long id,
    String metalType,
    String purityCode,
    Integer touchPerMille,
    BigDecimal ratePerGram,
    LocalDate effectiveDate,
    boolean current
) {
    public static GoldRateDto from(GoldRate entity) {
        return new GoldRateDto(
            entity.getId(),
            entity.getMetalType(),
            entity.getPurityCode(),
            entity.getTouchPerMille(),
            entity.getRatePerGram(),
            entity.getEffectiveDate(),
            entity.isCurrent()
        );
    }
}
