package com.Genexa.JewelleryOS_backend.customorders;

import com.Genexa.JewelleryOS_backend.customorders.CustomOrderDtos.CreateCustomOrderRequest;
import com.Genexa.JewelleryOS_backend.customorders.CustomOrderDtos.CustomOrderDto;
import com.Genexa.JewelleryOS_backend.customorders.CustomOrderDtos.UpdateCustomOrderRequest;
import com.Genexa.JewelleryOS_backend.customorders.CustomOrderDtos.UpdateCustomOrderStatusRequest;
import com.Genexa.JewelleryOS_backend.security.AuthService;
import com.Genexa.JewelleryOS_backend.security.TenantPrincipal;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/orders")
public class CustomOrderController {

    private final CustomOrderService orderService;

    public CustomOrderController(CustomOrderService orderService) {
        this.orderService = orderService;
    }

    @GetMapping
    public List<CustomOrderDto> listOrders() {
        TenantPrincipal principal = AuthService.requirePrincipal();
        return orderService.listOrders(principal);
    }

    @GetMapping("/{id}")
    public CustomOrderDto getById(@PathVariable Long id) {
        TenantPrincipal principal = AuthService.requirePrincipal();
        return orderService.getById(principal, id);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public CustomOrderDto createOrder(
        @RequestHeader(name = "Idempotency-Key", required = false) String idempotencyKey,
        @Valid @RequestBody CreateCustomOrderRequest request
    ) {
        TenantPrincipal principal = AuthService.requirePrincipal();
        return orderService.createOrder(principal, request, idempotencyKey);
    }

    @PutMapping("/{id}")
    public CustomOrderDto updateOrder(
        @PathVariable Long id,
        @Valid @RequestBody UpdateCustomOrderRequest request
    ) {
        TenantPrincipal principal = AuthService.requirePrincipal();
        return orderService.updateOrder(principal, id, request);
    }

    @PatchMapping("/{id}/status")
    public CustomOrderDto updateStatus(
        @PathVariable Long id,
        @Valid @RequestBody UpdateCustomOrderStatusRequest request
    ) {
        TenantPrincipal principal = AuthService.requirePrincipal();
        return orderService.updateStatus(principal, id, request);
    }
}
