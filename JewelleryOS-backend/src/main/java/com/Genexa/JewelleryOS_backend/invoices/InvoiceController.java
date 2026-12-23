package com.Genexa.JewelleryOS_backend.invoices;

import com.Genexa.JewelleryOS_backend.invoices.InvoiceDtos.InvoiceDto;
import com.Genexa.JewelleryOS_backend.security.AuthService;
import com.Genexa.JewelleryOS_backend.security.TenantPrincipal;
import java.util.List;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/invoices")
public class InvoiceController {

    private final InvoiceService invoiceService;
    private final InvoicePdfService invoicePdfService;

    public InvoiceController(InvoiceService invoiceService, InvoicePdfService invoicePdfService) {
        this.invoiceService = invoiceService;
        this.invoicePdfService = invoicePdfService;
    }

    @GetMapping
    public List<InvoiceDto> listAll() {
        TenantPrincipal principal = AuthService.requirePrincipal();
        return invoiceService.listAll(principal.organizationId());
    }

    @GetMapping("/{id}")
    public InvoiceDto getById(@PathVariable Long id) {
        TenantPrincipal principal = AuthService.requirePrincipal();
        return invoiceService.getById(principal.organizationId(), id);
    }

    @GetMapping("/number/{invoiceNumber}")
    public InvoiceDto getByNumber(@PathVariable String invoiceNumber) {
        TenantPrincipal principal = AuthService.requirePrincipal();
        return invoiceService.getByNumber(principal.organizationId(), invoiceNumber);
    }

    @GetMapping("/{id}/pdf")
    public ResponseEntity<byte[]> downloadPdf(@PathVariable Long id) {
        TenantPrincipal principal = AuthService.requirePrincipal();
        InvoiceDto invoice = invoiceService.getById(principal.organizationId(), id);
        byte[] pdf = invoicePdfService.generatePdf(invoice);
        return ResponseEntity.ok()
            .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + invoice.invoiceNumber() + ".pdf\"")
            .contentType(MediaType.APPLICATION_PDF)
            .body(pdf);
    }
}
