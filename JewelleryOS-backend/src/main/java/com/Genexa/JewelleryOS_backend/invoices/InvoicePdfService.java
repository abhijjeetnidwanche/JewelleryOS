package com.Genexa.JewelleryOS_backend.invoices;

import com.Genexa.JewelleryOS_backend.invoices.InvoiceDtos.InvoiceDto;
import com.Genexa.JewelleryOS_backend.invoices.InvoiceDtos.InvoiceItemDto;
import com.Genexa.JewelleryOS_backend.payments.PaymentDtos.PaymentDto;
import com.lowagie.text.*;
import com.lowagie.text.pdf.*;
import java.awt.Color;
import java.io.ByteArrayOutputStream;
import java.math.BigDecimal;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import org.springframework.stereotype.Service;

@Service
public class InvoicePdfService {

    private static final Color PLUM = new Color(42, 27, 61);
    private static final Color GOLD = new Color(201, 149, 60);
    private static final Color LIGHT_BG = new Color(245, 243, 248);
    private static final Color BORDER = new Color(231, 226, 238);
    private static final Color MUTED = new Color(110, 101, 128);
    private static final Color INK = new Color(36, 26, 51);

    private static final DateTimeFormatter DATE_FMT = DateTimeFormatter.ofPattern("dd MMM yyyy");
    private static final DateTimeFormatter TIME_FMT = DateTimeFormatter.ofPattern("hh:mm a");

    public byte[] generatePdf(InvoiceDto inv) {
        try (ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Document doc = new Document(PageSize.A4, 28, 28, 28, 28);
            PdfWriter.getInstance(doc, out);
            doc.open();

            Font titleFont = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 18, PLUM);
            Font subTitleFont = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 10, GOLD);
            Font boldFont = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 9, INK);
            Font regularFont = FontFactory.getFont(FontFactory.HELVETICA, 9, INK);
            Font mutedFont = FontFactory.getFont(FontFactory.HELVETICA, 8, MUTED);
            Font thFont = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 8, Color.WHITE);
            Font tdFont = FontFactory.getFont(FontFactory.HELVETICA, 8, INK);
            Font totalFont = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 12, PLUM);

            // Header Banner
            PdfPTable header = new PdfPTable(2);
            header.setWidthPercentage(100);
            header.setWidths(new float[]{60f, 40f});

            PdfPCell bizCell = new PdfPCell();
            bizCell.setBorder(Rectangle.NO_BORDER);
            bizCell.addElement(new Paragraph(safe(inv.businessName()), titleFont));
            if (inv.branchName() != null && !inv.branchName().isBlank()) {
                bizCell.addElement(new Paragraph("Branch: " + inv.branchName(), subTitleFont));
            }
            if (inv.businessAddress() != null) {
                bizCell.addElement(new Paragraph(inv.businessAddress(), mutedFont));
            }
            String contact = joinNonBlank(" | ",
                inv.businessPhone() != null ? "Ph: " + inv.businessPhone() : null,
                inv.businessEmail() != null ? inv.businessEmail() : null,
                inv.businessGstin() != null ? "GSTIN: " + inv.businessGstin() : null);
            if (!contact.isEmpty()) {
                bizCell.addElement(new Paragraph(contact, mutedFont));
            }
            header.addCell(bizCell);

            PdfPCell invMetaCell = new PdfPCell();
            invMetaCell.setBorder(Rectangle.BOX);
            invMetaCell.setBorderColor(BORDER);
            invMetaCell.setBackgroundColor(LIGHT_BG);
            invMetaCell.setPadding(8);
            Paragraph pTitle = new Paragraph("TAX INVOICE", subTitleFont);
            pTitle.setAlignment(Element.ALIGN_RIGHT);
            invMetaCell.addElement(pTitle);
            Paragraph pNo = new Paragraph(safe(inv.invoiceNumber()), boldFont);
            pNo.setAlignment(Element.ALIGN_RIGHT);
            invMetaCell.addElement(pNo);
            var localDt = inv.issuedAt().atZone(ZoneId.systemDefault());
            Paragraph pDt = new Paragraph("Date: " + DATE_FMT.format(localDt) + "  Time: " + TIME_FMT.format(localDt), mutedFont);
            pDt.setAlignment(Element.ALIGN_RIGHT);
            invMetaCell.addElement(pDt);
            Paragraph pSt = new Paragraph("Status: " + safe(inv.paymentStatus()), boldFont);
            pSt.setAlignment(Element.ALIGN_RIGHT);
            invMetaCell.addElement(pSt);
            header.addCell(invMetaCell);
            doc.add(header);

            doc.add(Chunk.NEWLINE);

            // Customer Box
            PdfPTable custBox = new PdfPTable(1);
            custBox.setWidthPercentage(100);
            PdfPCell cCell = new PdfPCell();
            cCell.setBorderColor(BORDER);
            cCell.setPadding(8);
            cCell.addElement(new Paragraph("BILLED TO", mutedFont));
            cCell.addElement(new Paragraph(safe(inv.customerName()), boldFont));
            String custDetails = joinNonBlank(" | ",
                inv.customerMobile() != null ? "Mobile: " + inv.customerMobile() : null,
                inv.customerGstin() != null ? "GSTIN: " + inv.customerGstin() : null);
            if (!custDetails.isEmpty()) {
                cCell.addElement(new Paragraph(custDetails, regularFont));
            }
            if (inv.customerAddress() != null && !inv.customerAddress().isBlank()) {
                cCell.addElement(new Paragraph(inv.customerAddress(), mutedFont));
            }
            custBox.addCell(cCell);
            doc.add(custBox);

            doc.add(Chunk.NEWLINE);

            // Items Table
            PdfPTable table = new PdfPTable(11);
            table.setWidthPercentage(100);
            table.setWidths(new float[]{11f, 17f, 6f, 7f, 7f, 7f, 5f, 9f, 11f, 8f, 12f});
            String[] headers = {"SKU", "Item", "Purity", "Gross(g)", "Stone(g)", "Net(g)", "Qty", "Rate/g", "Mkg+Wast", "GST", "Amount"};
            for (int i = 0; i < headers.length; i++) {
                PdfPCell h = new PdfPCell(new Phrase(headers[i], thFont));
                h.setBackgroundColor(PLUM);
                h.setPadding(5);
                h.setHorizontalAlignment(i >= 3 ? Element.ALIGN_RIGHT : Element.ALIGN_LEFT);
                table.addCell(h);
            }

            for (InvoiceItemDto item : inv.items()) {
                BigDecimal qty = BigDecimal.valueOf(item.quantity());
                BigDecimal mkgWast = item.makingAmount().add(item.wastageAmount()).multiply(qty);
                BigDecimal gstTot = item.gstAmount().multiply(qty);

                addTd(table, item.sku(), tdFont, Element.ALIGN_LEFT);
                addTd(table, item.productName(), tdFont, Element.ALIGN_LEFT);
                addTd(table, item.purityCode(), tdFont, Element.ALIGN_LEFT);
                addTd(table, item.grossWeight().toPlainString(), tdFont, Element.ALIGN_RIGHT);
                addTd(table, item.stoneWeight().toPlainString(), tdFont, Element.ALIGN_RIGHT);
                addTd(table, item.netWeight().toPlainString(), tdFont, Element.ALIGN_RIGHT);
                addTd(table, String.valueOf(item.quantity()), tdFont, Element.ALIGN_RIGHT);
                addTd(table, money(item.goldRate()), tdFont, Element.ALIGN_RIGHT);
                addTd(table, money(mkgWast), tdFont, Element.ALIGN_RIGHT);
                addTd(table, money(gstTot), tdFont, Element.ALIGN_RIGHT);
                addTd(table, money(item.lineTotal()), boldFont, Element.ALIGN_RIGHT);
            }
            doc.add(table);

            doc.add(Chunk.NEWLINE);

            // Summary & Payment Grid
            PdfPTable summaryGrid = new PdfPTable(2);
            summaryGrid.setWidthPercentage(100);
            summaryGrid.setWidths(new float[]{52f, 48f});

            PdfPCell leftCol = new PdfPCell();
            leftCol.setBorder(Rectangle.NO_BORDER);
            leftCol.setPaddingRight(10);

            if (inv.oldGoldExchange() != null) {
                var og = inv.oldGoldExchange();
                leftCol.addElement(new Paragraph("OLD GOLD EXCHANGE DETAILS", boldFont));
                leftCol.addElement(new Paragraph(
                    String.format("Gross: %sg | Deduction: %sg | Net: %sg | Touch: %d | Fine: %sg",
                        og.grossWeight(), og.stoneWeight(), og.netGoldWeight(), og.purityTouch(), og.fineWeight()),
                    mutedFont));
                leftCol.addElement(new Paragraph(
                    String.format("24K Rate: %s/g | Refining: %s%% | Credit: %s (%s)",
                        money(og.applicableGoldRate()), og.deductionPercent(), money(og.finalExchangeAmount()), safe(og.testingResult())),
                    regularFont));
                leftCol.addElement(Chunk.NEWLINE);
            }

            leftCol.addElement(new Paragraph("PAYMENT TRANSACTIONS", boldFont));
            if (inv.payments().isEmpty()) {
                leftCol.addElement(new Paragraph("No payment recorded yet.", mutedFont));
            } else {
                for (PaymentDto p : inv.payments()) {
                    String ref = (p.referenceNumber() != null && !p.referenceNumber().isBlank())
                        ? " (Ref: " + p.referenceNumber() + ")" : "";
                    leftCol.addElement(new Paragraph(p.paymentMethod() + ": " + money(p.amount()) + ref, regularFont));
                }
            }
            leftCol.addElement(Chunk.NEWLINE);
            leftCol.addElement(new Paragraph("Amount in Words:", mutedFont));
            leftCol.addElement(new Paragraph(safe(inv.amountInWords()), boldFont));
            summaryGrid.addCell(leftCol);

            PdfPCell rightCol = new PdfPCell();
            rightCol.setBorderColor(BORDER);
            rightCol.setBackgroundColor(LIGHT_BG);
            rightCol.setPadding(8);

            PdfPTable totals = new PdfPTable(2);
            totals.setWidthPercentage(100);
            addSummaryRow(totals, "Subtotal", money(inv.subtotal()), regularFont);
            if (inv.discountAmount().compareTo(BigDecimal.ZERO) > 0) {
                addSummaryRow(totals, "Discount (" + inv.discountPercent() + "%)", "-" + money(inv.discountAmount()), regularFont);
            }
            addSummaryRow(totals, "Taxable Amount", money(inv.taxableAmount()), regularFont);
            if (inv.igstAmount().compareTo(BigDecimal.ZERO) > 0) {
                addSummaryRow(totals, "IGST", money(inv.igstAmount()), regularFont);
            } else {
                addSummaryRow(totals, "CGST", money(inv.cgstAmount()), regularFont);
                addSummaryRow(totals, "SGST", money(inv.sgstAmount()), regularFont);
            }
            if (inv.additionalCharges().compareTo(BigDecimal.ZERO) > 0) {
                addSummaryRow(totals, "Additional Charges", money(inv.additionalCharges()), regularFont);
            }
            if (inv.roundOff().compareTo(BigDecimal.ZERO) != 0) {
                addSummaryRow(totals, "Round Off", money(inv.roundOff()), mutedFont);
            }
            addSummaryRow(totals, "Invoice Total", money(inv.invoiceTotal()), boldFont);
            if (inv.oldGoldAmount().compareTo(BigDecimal.ZERO) > 0) {
                addSummaryRow(totals, "Old Gold Exchange", "-" + money(inv.oldGoldAmount()), regularFont);
            }
            addSummaryRow(totals, "Net Payable", money(inv.netPayable()), totalFont);
            addSummaryRow(totals, "Amount Received", money(inv.amountReceived()), boldFont);
            addSummaryRow(totals, "Balance Due", money(inv.balanceDue()), boldFont);
            rightCol.addElement(totals);
            summaryGrid.addCell(rightCol);
            doc.add(summaryGrid);

            doc.add(Chunk.NEWLINE);

            // Terms & Signature
            PdfPTable footer = new PdfPTable(2);
            footer.setWidthPercentage(100);
            footer.setWidths(new float[]{65f, 35f});
            PdfPCell termsCell = new PdfPCell();
            termsCell.setBorder(Rectangle.NO_BORDER);
            termsCell.addElement(new Paragraph("Terms & Conditions", boldFont));
            termsCell.addElement(new Paragraph(safe(inv.termsAndConditions()), mutedFont));
            footer.addCell(termsCell);

            PdfPCell sigCell = new PdfPCell();
            sigCell.setBorder(Rectangle.NO_BORDER);
            Paragraph forOrg = new Paragraph("For " + safe(inv.businessName()), boldFont);
            forOrg.setAlignment(Element.ALIGN_RIGHT);
            sigCell.addElement(forOrg);
            sigCell.addElement(Chunk.NEWLINE);
            sigCell.addElement(Chunk.NEWLINE);
            Paragraph authSig = new Paragraph("Authorized Signatory", mutedFont);
            authSig.setAlignment(Element.ALIGN_RIGHT);
            sigCell.addElement(authSig);
            footer.addCell(sigCell);
            doc.add(footer);

            doc.close();
            return out.toByteArray();
        } catch (Exception e) {
            throw new IllegalStateException("Failed to generate invoice PDF", e);
        }
    }

    private void addTd(PdfPTable t, String text, Font f, int align) {
        PdfPCell c = new PdfPCell(new Phrase(safe(text), f));
        c.setBorderColor(BORDER);
        c.setPadding(4);
        c.setHorizontalAlignment(align);
        t.addCell(c);
    }

    private void addSummaryRow(PdfPTable t, String label, String value, Font f) {
        PdfPCell l = new PdfPCell(new Phrase(label, f));
        l.setBorder(Rectangle.NO_BORDER);
        l.setPadding(3);
        t.addCell(l);
        PdfPCell v = new PdfPCell(new Phrase(value, f));
        v.setBorder(Rectangle.NO_BORDER);
        v.setPadding(3);
        v.setHorizontalAlignment(Element.ALIGN_RIGHT);
        t.addCell(v);
    }

    private String money(BigDecimal v) {
        return "Rs. " + (v == null ? "0.00" : v.toPlainString());
    }

    private String safe(String s) {
        return s == null ? "" : s;
    }

    private String joinNonBlank(String sep, String... parts) {
        StringBuilder sb = new StringBuilder();
        for (String p : parts) {
            if (p != null && !p.isBlank()) {
                if (sb.length() > 0) sb.append(sep);
                sb.append(p);
            }
        }
        return sb.toString();
    }
}
