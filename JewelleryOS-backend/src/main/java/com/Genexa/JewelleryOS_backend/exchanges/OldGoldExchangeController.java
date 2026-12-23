package com.Genexa.JewelleryOS_backend.exchanges;

import com.Genexa.JewelleryOS_backend.exchanges.ExchangeDtos.OldGoldExchangeDto;
import com.Genexa.JewelleryOS_backend.exchanges.ExchangeDtos.OldGoldExchangeRequest;
import com.Genexa.JewelleryOS_backend.security.AuthService;
import com.Genexa.JewelleryOS_backend.security.TenantPrincipal;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/exchanges")
public class OldGoldExchangeController {

    private final OldGoldExchangeService exchangeService;

    public OldGoldExchangeController(OldGoldExchangeService exchangeService) {
        this.exchangeService = exchangeService;
    }

    @GetMapping
    public List<OldGoldExchangeDto> listAll() {
        TenantPrincipal principal = AuthService.requirePrincipal();
        return exchangeService.listAll(principal.organizationId());
    }

    @GetMapping("/{id}")
    public OldGoldExchangeDto getById(@PathVariable Long id) {
        TenantPrincipal principal = AuthService.requirePrincipal();
        return exchangeService.getById(principal.organizationId(), id);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public OldGoldExchangeDto create(@Valid @RequestBody OldGoldExchangeRequest request) {
        TenantPrincipal principal = AuthService.requirePrincipal();
        return exchangeService.createStandalone(principal, request);
    }
}
