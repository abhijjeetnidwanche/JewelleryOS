package com.Genexa.JewelleryOS_backend.repairs;

import com.Genexa.JewelleryOS_backend.repairs.RepairDtos.CreateRepairRequest;
import com.Genexa.JewelleryOS_backend.repairs.RepairDtos.RepairDto;
import com.Genexa.JewelleryOS_backend.repairs.RepairDtos.UpdateRepairStatusRequest;
import com.Genexa.JewelleryOS_backend.security.AuthService;
import com.Genexa.JewelleryOS_backend.security.TenantPrincipal;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/repairs")
public class RepairController {

    private final RepairService repairService;

    public RepairController(RepairService repairService) {
        this.repairService = repairService;
    }

    @GetMapping
    public List<RepairDto> listRepairs() {
        TenantPrincipal principal = AuthService.requirePrincipal();
        return repairService.listRepairs(principal);
    }

    @GetMapping("/{id}")
    public RepairDto getById(@PathVariable Long id) {
        TenantPrincipal principal = AuthService.requirePrincipal();
        return repairService.getById(principal, id);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public RepairDto createRepair(
        @RequestHeader(name = "Idempotency-Key", required = false) String idempotencyKey,
        @Valid @RequestBody CreateRepairRequest request
    ) {
        TenantPrincipal principal = AuthService.requirePrincipal();
        return repairService.createRepair(principal, request, idempotencyKey);
    }

    @PatchMapping("/{id}/status")
    public RepairDto updateStatus(
        @PathVariable Long id,
        @Valid @RequestBody UpdateRepairStatusRequest request
    ) {
        TenantPrincipal principal = AuthService.requirePrincipal();
        return repairService.updateStatus(principal, id, request);
    }
}
