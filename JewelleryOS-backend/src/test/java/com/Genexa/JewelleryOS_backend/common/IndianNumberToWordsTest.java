package com.Genexa.JewelleryOS_backend.common;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.math.BigDecimal;
import org.junit.jupiter.api.Test;

class IndianNumberToWordsTest {

    @Test
    void convertsAmountsToIndianWords() {
        assertEquals("Rupees Zero Only", IndianNumberToWords.convert(BigDecimal.ZERO));
        assertEquals("Rupees One Lakh Fifty Six Thousand Seven Hundred Eighty One Only",
            IndianNumberToWords.convert(new BigDecimal("156781.00")));
        assertEquals("Rupees One Thousand Two Hundred Thirty Four and Fifty Paise Only",
            IndianNumberToWords.convert(new BigDecimal("1234.50")));
    }
}
