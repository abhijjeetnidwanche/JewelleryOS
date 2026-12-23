package com.Genexa.JewelleryOS_backend.goldschemes;

import com.Genexa.JewelleryOS_backend.goldschemes.GoldSchemeDtos.CreateGoldSchemeRequest;
import com.Genexa.JewelleryOS_backend.goldschemes.GoldSchemeDtos.GoldSchemeDto;
import com.Genexa.JewelleryOS_backend.goldschemes.GoldSchemeDtos.UpdateGoldSchemeRequest;
import com.Genexa.JewelleryOS_backend.goldschemes.GoldSchemeDtos.UpdateInstalmentsRequest;
import com.Genexa.JewelleryOS_backend.security.AuthService;
import com.Genexa.JewelleryOS_backend.security.TenantPrincipal;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/schemes")
public class GoldSchemeController {

    private final GoldSchemeService schemeService;

    public GoldSchemeController(GoldSchemeService schemeService) {
        this.schemeService = schemeService;
    }

    @GetMapping
    public List<GoldSchemeDto> listSchemes() {
        TenantPrincipal principal = AuthService.requirePrincipal();
        return schemeService.listSchemes(principal);
    }

    @GetMapping("/{id}")
    public GoldSchemeDto getById(@PathVariable Long id) {
        TenantPrincipal principal = AuthService.requirePrincipal();
        return schemeService.getById(principal, id);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public GoldSchemeDto createScheme(
        @RequestHeader(name = "Idempotency-Key", required = false) String idempotencyKey,
        @Valid @RequestBody CreateGoldSchemeRequest request
    ) {
        TenantPrincipal principal = AuthService.requirePrincipal();
        return schemeService.createScheme(principal, request, idempotencyKey);
    }

    @PutMapping("/{id}")
    public GoldSchemeDto updateScheme(
        @PathVariable Long id,
        @Valid @RequestBody UpdateGoldSchemeRequest request
    ) {
        TenantPrincipal principal = AuthService.requirePrincipal();
        return schemeService.updateScheme(principal, id, request);
    }

    @PatchMapping("/{id}/instalments")
    public GoldSchemeDto updateInstalments(
        @PathVariable Long id,
        @Valid @RequestBody UpdateInstalmentsRequest request
    ) {
        TenantPrincipal principal = AuthService.requirePrincipal();
        return schemeService.updateInstalments(principal, id, request);
    }
}
