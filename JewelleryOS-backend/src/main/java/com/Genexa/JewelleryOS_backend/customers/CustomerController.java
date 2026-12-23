package com.Genexa.JewelleryOS_backend.customers;

import com.Genexa.JewelleryOS_backend.customers.CustomerDtos.CreateCustomerRequest;
import com.Genexa.JewelleryOS_backend.customers.CustomerDtos.CustomerDto;
import com.Genexa.JewelleryOS_backend.security.AuthService;
import com.Genexa.JewelleryOS_backend.security.TenantPrincipal;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/customers")
public class CustomerController {

    private final CustomerService customerService;

    public CustomerController(CustomerService customerService) {
        this.customerService = customerService;
    }

    @GetMapping
    public List<CustomerDto> listAll(
        @RequestParam(name = "includeWalkIn", defaultValue = "true") boolean includeWalkIn
    ) {
        TenantPrincipal principal = AuthService.requirePrincipal();
        if (includeWalkIn) {
            return customerService.listAll(principal.organizationId());
        }
        return customerService.listNamedCustomers(principal.organizationId());
    }

    @GetMapping("/search")
    public List<CustomerDto> search(@RequestParam(name = "q", defaultValue = "") String query) {
        TenantPrincipal principal = AuthService.requirePrincipal();
        return customerService.search(principal.organizationId(), query);
    }

    @GetMapping("/{id}")
    public CustomerDto getById(@PathVariable Long id) {
        TenantPrincipal principal = AuthService.requirePrincipal();
        return customerService.getById(principal.organizationId(), id);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public CustomerDto create(@Valid @RequestBody CreateCustomerRequest request) {
        TenantPrincipal principal = AuthService.requirePrincipal();
        return customerService.create(principal, request);
    }
}
