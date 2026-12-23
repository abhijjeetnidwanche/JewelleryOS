package com.Genexa.JewelleryOS_backend.purchases;

import com.Genexa.JewelleryOS_backend.purchases.PurchaseDtos.CreatePurchaseRequest;
import com.Genexa.JewelleryOS_backend.purchases.PurchaseDtos.PurchaseDto;
import com.Genexa.JewelleryOS_backend.security.AuthService;
import com.Genexa.JewelleryOS_backend.security.TenantPrincipal;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/purchases")
public class PurchaseController {

    private final PurchaseService purchaseService;

    public PurchaseController(PurchaseService purchaseService) {
        this.purchaseService = purchaseService;
    }

    @GetMapping
    public List<PurchaseDto> listPurchases() {
        TenantPrincipal principal = AuthService.requirePrincipal();
        return purchaseService.listPurchases(principal);
    }

    @GetMapping("/{id}")
    public PurchaseDto getById(@PathVariable Long id) {
        TenantPrincipal principal = AuthService.requirePrincipal();
        return purchaseService.getById(principal, id);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public PurchaseDto createPurchase(
        @RequestHeader(name = "Idempotency-Key", required = false) String idempotencyKey,
        @Valid @RequestBody CreatePurchaseRequest request
    ) {
        TenantPrincipal principal = AuthService.requirePrincipal();
        return purchaseService.createPurchase(principal, request, idempotencyKey);
    }
}
