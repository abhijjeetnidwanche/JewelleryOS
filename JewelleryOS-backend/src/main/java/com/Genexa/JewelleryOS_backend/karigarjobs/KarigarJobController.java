package com.Genexa.JewelleryOS_backend.karigarjobs;

import com.Genexa.JewelleryOS_backend.karigarjobs.KarigarJobDtos.CreateKarigarJobRequest;
import com.Genexa.JewelleryOS_backend.karigarjobs.KarigarJobDtos.KarigarJobDto;
import com.Genexa.JewelleryOS_backend.karigarjobs.KarigarJobDtos.UpdateKarigarJobRequest;
import com.Genexa.JewelleryOS_backend.karigarjobs.KarigarJobDtos.UpdateKarigarJobStatusRequest;
import com.Genexa.JewelleryOS_backend.karigarjobs.KarigarJobDtos.UpdateReceivedMetalRequest;
import com.Genexa.JewelleryOS_backend.security.AuthService;
import com.Genexa.JewelleryOS_backend.security.TenantPrincipal;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/karigar/jobs")
public class KarigarJobController {

    private final KarigarJobService jobService;

    public KarigarJobController(KarigarJobService jobService) {
        this.jobService = jobService;
    }

    @GetMapping
    public List<KarigarJobDto> listJobs() {
        TenantPrincipal principal = AuthService.requirePrincipal();
        return jobService.listJobs(principal);
    }

    @GetMapping("/{id}")
    public KarigarJobDto getById(@PathVariable Long id) {
        TenantPrincipal principal = AuthService.requirePrincipal();
        return jobService.getById(principal, id);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public KarigarJobDto createJob(
        @RequestHeader(name = "Idempotency-Key", required = false) String idempotencyKey,
        @Valid @RequestBody CreateKarigarJobRequest request
    ) {
        TenantPrincipal principal = AuthService.requirePrincipal();
        return jobService.createJob(principal, request, idempotencyKey);
    }

    @PutMapping("/{id}")
    public KarigarJobDto updateJob(
        @PathVariable Long id,
        @Valid @RequestBody UpdateKarigarJobRequest request
    ) {
        TenantPrincipal principal = AuthService.requirePrincipal();
        return jobService.updateJob(principal, id, request);
    }

    @PatchMapping("/{id}/received")
    public KarigarJobDto updateReceivedMetal(
        @PathVariable Long id,
        @Valid @RequestBody UpdateReceivedMetalRequest request
    ) {
        TenantPrincipal principal = AuthService.requirePrincipal();
        return jobService.updateReceivedMetal(principal, id, request);
    }

    @PatchMapping("/{id}/status")
    public KarigarJobDto updateStatus(
        @PathVariable Long id,
        @Valid @RequestBody UpdateKarigarJobStatusRequest request
    ) {
        TenantPrincipal principal = AuthService.requirePrincipal();
        return jobService.updateStatus(principal, id, request);
    }

    @PatchMapping("/{id}/complete")
    public KarigarJobDto markCompleted(@PathVariable Long id) {
        TenantPrincipal principal = AuthService.requirePrincipal();
        return jobService.markCompleted(principal, id);
    }
}
