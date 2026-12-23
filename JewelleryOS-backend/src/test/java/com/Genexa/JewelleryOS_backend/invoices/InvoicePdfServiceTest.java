package com.Genexa.JewelleryOS_backend.invoices;

import static org.junit.jupiter.api.Assertions.*;

import com.Genexa.JewelleryOS_backend.invoices.InvoiceDtos.InvoiceDto;
import com.Genexa.JewelleryOS_backend.invoices.InvoiceDtos.InvoiceItemDto;
import com.Genexa.JewelleryOS_backend.payments.PaymentDtos.PaymentDto;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.Test;

class InvoicePdfServiceTest {

    @Test
    void generatesValidPdfBytes() {
        InvoicePdfService pdfService = new InvoicePdfService();
        InvoiceDto dto = new InvoiceDto(
            1L, 1L, 2L, "INV-0001", Instant.now(),
            "My Jewellers", "27AABCM1234F1Z5", "14 Zaveri Bazaar, Mumbai", "+91 98200 11223", "billing@myjewellers.in", null,
            "Main Showroom", "14 Zaveri Bazaar, Mumbai",
            "Aarav Sharma", "9820112233", "Bandra West, Mumbai", null,
            new BigDecimal("152215.00"), BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO,
            new BigDecimal("152215.00"), new BigDecimal("2283.23"), new BigDecimal("2283.22"), BigDecimal.ZERO,
            new BigDecimal("4566.45"), BigDecimal.ZERO, new BigDecimal("-0.45"),
            new BigDecimal("156781.00"), new BigDecimal("156781.00"), new BigDecimal("156781.00"), BigDecimal.ZERO,
            "PAID", "Rupees One Lakh Fifty Six Thousand Seven Hundred Eighty One Only",
            "BIS Hallmarked purity guaranteed.",
            List.of(new InvoiceItemDto(
                1L, 1L, "NK-001", "890100100001", "Temple necklace", "Necklace", "GOLD", "22K", "7113",
                1, new BigDecimal("18.500"), new BigDecimal("2.000"), new BigDecimal("16.500"),
                new BigDecimal("7000.00"), new BigDecimal("115500.00"), new BigDecimal("500.00"), new BigDecimal("8250.00"),
                new BigDecimal("3.00"), new BigDecimal("3465.00"), new BigDecimal("25000.00"), BigDecimal.ZERO,
                new BigDecimal("152215.00"), BigDecimal.ZERO, BigDecimal.ZERO, new BigDecimal("152215.00"),
                new BigDecimal("3.00"), new BigDecimal("4566.45"), new BigDecimal("-0.45"),
                new BigDecimal("156781.00"), new BigDecimal("156781.00")
            )),
            List.of(new PaymentDto(1L, 1L, 1L, 2L, "UPI", new BigDecimal("156781.00"), "UTR123456", Instant.now(), null)),
            null
        );

        byte[] pdf = pdfService.generatePdf(dto);
        assertTrue(pdf.length > 1000);
        String header = new String(pdf, 0, 4);
        assertEquals("%PDF", header);
    }
}
