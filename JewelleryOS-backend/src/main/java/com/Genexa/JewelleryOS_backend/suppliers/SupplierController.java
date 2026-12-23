package com.Genexa.JewelleryOS_backend.suppliers;

import com.Genexa.JewelleryOS_backend.security.AuthService;
import com.Genexa.JewelleryOS_backend.security.TenantPrincipal;
import com.Genexa.JewelleryOS_backend.suppliers.SupplierDtos.CreateSupplierRequest;
import com.Genexa.JewelleryOS_backend.suppliers.SupplierDtos.RecordSupplierPaymentRequest;
import com.Genexa.JewelleryOS_backend.suppliers.SupplierDtos.SupplierDto;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/suppliers")
public class SupplierController {

    private final SupplierService supplierService;

    public SupplierController(SupplierService supplierService) {
        this.supplierService = supplierService;
    }

    @GetMapping
    public List<SupplierDto> listSuppliers() {
        TenantPrincipal principal = AuthService.requirePrincipal();
        return supplierService.listSuppliers(principal.organizationId());
    }

    @GetMapping("/{id}")
    public SupplierDto getById(@PathVariable Long id) {
        TenantPrincipal principal = AuthService.requirePrincipal();
        return supplierService.getById(principal.organizationId(), id);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public SupplierDto create(
        @RequestHeader(name = "Idempotency-Key", required = false) String idempotencyKey,
        @Valid @RequestBody CreateSupplierRequest request
    ) {
        TenantPrincipal principal = AuthService.requirePrincipal();
        return supplierService.create(principal, request, idempotencyKey);
    }

    @PostMapping("/{id}/payments")
    public SupplierDto recordPayment(
        @PathVariable Long id,
        @Valid @RequestBody RecordSupplierPaymentRequest request
    ) {
        TenantPrincipal principal = AuthService.requirePrincipal();
        return supplierService.recordPayment(principal, id, request);
    }
}
