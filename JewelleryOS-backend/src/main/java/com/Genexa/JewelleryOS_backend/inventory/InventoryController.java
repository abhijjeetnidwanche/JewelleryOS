package com.Genexa.JewelleryOS_backend.inventory;

import com.Genexa.JewelleryOS_backend.security.AuthService;
import com.Genexa.JewelleryOS_backend.security.TenantPrincipal;
import java.util.List;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/inventory/items")
public class InventoryController {

    private final InventoryService inventoryService;

    public InventoryController(InventoryService inventoryService) {
        this.inventoryService = inventoryService;
    }

    @GetMapping
    public List<ProductDto> listItems() {
        TenantPrincipal principal = AuthService.requirePrincipal();
        return inventoryService.listItems(principal);
    }

    @GetMapping("/search")
    public List<ProductDto> searchItems(@RequestParam(name = "q", defaultValue = "") String query) {
        TenantPrincipal principal = AuthService.requirePrincipal();
        return inventoryService.searchItems(principal, query);
    }

    @GetMapping("/sku/{sku}")
    public ProductDto getBySku(@PathVariable String sku) {
        TenantPrincipal principal = AuthService.requirePrincipal();
        return inventoryService.getBySkuOrBarcode(principal, sku);
    }
}
