package com.Genexa.JewelleryOS_backend.sales;

import com.Genexa.JewelleryOS_backend.sales.SaleDtos.CreateSaleRequest;
import com.Genexa.JewelleryOS_backend.sales.SaleDtos.SaleResponse;
import com.Genexa.JewelleryOS_backend.sales.SaleDtos.SaleSummaryDto;
import com.Genexa.JewelleryOS_backend.security.AuthService;
import com.Genexa.JewelleryOS_backend.security.TenantPrincipal;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/sales")
public class SaleController {

    private final SaleService saleService;

    public SaleController(SaleService saleService) {
        this.saleService = saleService;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public SaleResponse createSale(
        @RequestHeader(name = "Idempotency-Key", required = false) String idempotencyKey,
        @Valid @RequestBody CreateSaleRequest request
    ) {
        TenantPrincipal principal = AuthService.requirePrincipal();
        return saleService.createSale(principal, request, idempotencyKey);
    }

    @GetMapping
    public List<SaleSummaryDto> listSales() {
        TenantPrincipal principal = AuthService.requirePrincipal();
        return saleService.listSales(principal.organizationId());
    }

    @GetMapping("/{id}")
    public SaleResponse getSale(@PathVariable Long id) {
        TenantPrincipal principal = AuthService.requirePrincipal();
        return saleService.getSale(principal.organizationId(), id);
    }
}
