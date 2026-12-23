package com.Genexa.JewelleryOS_backend.goldrates;

import com.Genexa.JewelleryOS_backend.security.AuthService;
import com.Genexa.JewelleryOS_backend.security.TenantPrincipal;
import java.util.List;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/gold-rates")
public class GoldRateController {

    private final GoldRateService goldRateService;

    public GoldRateController(GoldRateService goldRateService) {
        this.goldRateService = goldRateService;
    }

    @GetMapping
    public List<GoldRateDto> listAll() {
        TenantPrincipal principal = AuthService.requirePrincipal();
        return goldRateService.listAll(principal.organizationId());
    }

    @GetMapping("/current")
    public List<GoldRateDto> listCurrent() {
        TenantPrincipal principal = AuthService.requirePrincipal();
        return goldRateService.listCurrent(principal.organizationId());
    }
}
