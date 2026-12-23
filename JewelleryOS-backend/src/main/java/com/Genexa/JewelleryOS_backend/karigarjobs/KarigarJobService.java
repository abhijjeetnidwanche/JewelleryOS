package com.Genexa.JewelleryOS_backend.karigarjobs;

import com.Genexa.JewelleryOS_backend.common.BusinessException;
import com.Genexa.JewelleryOS_backend.common.ResourceNotFoundException;
import com.Genexa.JewelleryOS_backend.karigarjobs.KarigarJobDtos.CreateKarigarJobRequest;
import com.Genexa.JewelleryOS_backend.karigarjobs.KarigarJobDtos.KarigarJobDto;
import com.Genexa.JewelleryOS_backend.karigarjobs.KarigarJobDtos.UpdateKarigarJobRequest;
import com.Genexa.JewelleryOS_backend.karigarjobs.KarigarJobDtos.UpdateKarigarJobStatusRequest;
import com.Genexa.JewelleryOS_backend.karigarjobs.KarigarJobDtos.UpdateReceivedMetalRequest;
import com.Genexa.JewelleryOS_backend.security.TenantPrincipal;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class KarigarJobService {

    public static final Set<String> ALLOWED_STATUSES = Set.of(
        "Issued", "In work", "Received", "Completed", "Closed"
    );

    private static final BigDecimal ZERO_WEIGHT = BigDecimal.ZERO.setScale(3, RoundingMode.HALF_UP);

    private final KarigarJobRepository jobRepository;
    private final KarigarJobSequenceRepository sequenceRepository;

    public KarigarJobService(
        KarigarJobRepository jobRepository,
        KarigarJobSequenceRepository sequenceRepository
    ) {
        this.jobRepository = jobRepository;
        this.sequenceRepository = sequenceRepository;
    }

    @Transactional(readOnly = true)
    public List<KarigarJobDto> listJobs(TenantPrincipal principal) {
        return jobRepository
            .findByOrganizationIdAndBranchIdOrderByCreatedAtDescIdDesc(
                principal.organizationId(),
                principal.branchId()
            )
            .stream()
            .map(KarigarJobDto::from)
            .toList();
    }

    @Transactional(readOnly = true)
    public KarigarJobDto getById(TenantPrincipal principal, Long jobId) {
        KarigarJob job = findJob(principal, jobId);
        return KarigarJobDto.from(job);
    }

    @Transactional
    public KarigarJobDto createJob(
        TenantPrincipal principal,
        CreateKarigarJobRequest req,
        String headerIdempotencyKey
    ) {
        String idempotencyKey = resolveIdempotencyKey(req.idempotencyKey(), headerIdempotencyKey);
        if (idempotencyKey != null) {
            Optional<KarigarJob> existing = jobRepository
                .findByOrganizationIdAndIdempotencyKey(principal.organizationId(), idempotencyKey);
            if (existing.isPresent()) {
                return KarigarJobDto.from(existing.get());
            }
        }

        String karigarName = requireNonBlank(req.karigarName(), "INVALID_KARIGAR", "Karigar name is required.");
        String design = requireNonBlank(req.design(), "INVALID_DESIGN", "Design is required.");
        BigDecimal metalIssued = normalizeWeight(req.metalIssued(), "Metal issued");
        BigDecimal metalReceived = req.metalReceived() == null
            ? ZERO_WEIGHT
            : normalizeWeight(req.metalReceived(), "Received back weight");
        BigDecimal remainingMetal = computeRemainingMetal(metalIssued, metalReceived);

        String jobNumber = allocateJobNumber(principal.organizationId());

        if (idempotencyKey != null) {
            Optional<KarigarJob> existingAfterLock = jobRepository
                .findByOrganizationIdAndIdempotencyKey(principal.organizationId(), idempotencyKey);
            if (existingAfterLock.isPresent()) {
                return KarigarJobDto.from(existingAfterLock.get());
            }
        }

        String initialStatus = metalReceived.compareTo(BigDecimal.ZERO) > 0 ? "Received" : "Issued";
        Instant now = Instant.now();

        KarigarJob job = new KarigarJob();
        job.setOrganizationId(principal.organizationId());
        job.setBranchId(principal.branchId());
        job.setJobNumber(jobNumber);
        job.setKarigarName(karigarName);
        job.setDesign(design);
        job.setMetalIssued(metalIssued);
        job.setMetalReceived(metalReceived);
        job.setRemainingMetal(remainingMetal);
        job.setDueDate(req.dueDate());
        job.setStatus(initialStatus);
        job.setIdempotencyKey(idempotencyKey);
        job.setCreatedBy(principal.userId());
        job.setCreatedAt(now);
        job.setUpdatedAt(now);

        try {
            return KarigarJobDto.from(jobRepository.saveAndFlush(job));
        } catch (DataIntegrityViolationException ex) {
            if (idempotencyKey != null) {
                Optional<KarigarJob> existing = jobRepository
                    .findByOrganizationIdAndIdempotencyKey(principal.organizationId(), idempotencyKey);
                if (existing.isPresent()) {
                    return KarigarJobDto.from(existing.get());
                }
            }
            throw ex;
        }
    }

    @Transactional
    public KarigarJobDto updateJob(
        TenantPrincipal principal,
        Long jobId,
        UpdateKarigarJobRequest req
    ) {
        KarigarJob job = findJob(principal, jobId);

        String karigarName = requireNonBlank(req.karigarName(), "INVALID_KARIGAR", "Karigar name is required.");
        String design = requireNonBlank(req.design(), "INVALID_DESIGN", "Design is required.");
        BigDecimal metalIssued = normalizeWeight(req.metalIssued(), "Metal issued");
        BigDecimal metalReceived = normalizeWeight(req.metalReceived(), "Received back weight");
        BigDecimal remainingMetal = computeRemainingMetal(metalIssued, metalReceived);

        if (req.status() != null && !req.status().isBlank()) {
            job.setStatus(normalizeStatus(req.status()));
        }

        job.setKarigarName(karigarName);
        job.setDesign(design);
        job.setMetalIssued(metalIssued);
        job.setMetalReceived(metalReceived);
        job.setRemainingMetal(remainingMetal);
        job.setDueDate(req.dueDate());
        job.setUpdatedAt(Instant.now());

        return KarigarJobDto.from(jobRepository.save(job));
    }

    @Transactional
    public KarigarJobDto updateReceivedMetal(
        TenantPrincipal principal,
        Long jobId,
        UpdateReceivedMetalRequest req
    ) {
        KarigarJob job = findJob(principal, jobId);
        BigDecimal metalReceived = normalizeWeight(req.metalReceived(), "Received back weight");
        BigDecimal remainingMetal = computeRemainingMetal(job.getMetalIssued(), metalReceived);

        job.setMetalReceived(metalReceived);
        job.setRemainingMetal(remainingMetal);
        if ("Issued".equalsIgnoreCase(job.getStatus()) && metalReceived.compareTo(BigDecimal.ZERO) > 0) {
            job.setStatus("Received");
        }
        job.setUpdatedAt(Instant.now());

        return KarigarJobDto.from(jobRepository.save(job));
    }

    @Transactional
    public KarigarJobDto updateStatus(
        TenantPrincipal principal,
        Long jobId,
        UpdateKarigarJobStatusRequest req
    ) {
        String normalized = normalizeStatus(req.status());
        KarigarJob job = findJob(principal, jobId);
        job.setStatus(normalized);
        job.setUpdatedAt(Instant.now());
        return KarigarJobDto.from(jobRepository.save(job));
    }

    @Transactional
    public KarigarJobDto markCompleted(TenantPrincipal principal, Long jobId) {
        KarigarJob job = findJob(principal, jobId);
        job.setStatus("Completed");
        job.setUpdatedAt(Instant.now());
        return KarigarJobDto.from(jobRepository.save(job));
    }

    private KarigarJob findJob(TenantPrincipal principal, Long jobId) {
        return jobRepository
            .findByIdAndOrganizationIdAndBranchId(jobId, principal.organizationId(), principal.branchId())
            .orElseThrow(() -> new ResourceNotFoundException("Karigar job not found: " + jobId));
    }

    private String allocateJobNumber(Long organizationId) {
        KarigarJobSequence seq = sequenceRepository.findByOrganizationIdForUpdate(organizationId)
            .orElseGet(() -> {
                KarigarJobSequence created = new KarigarJobSequence();
                created.setOrganizationId(organizationId);
                created.setNextSeq(1L);
                return sequenceRepository.saveAndFlush(created);
            });
        long num = seq.getNextSeq();
        seq.setNextSeq(num + 1);
        sequenceRepository.save(seq);
        return String.format("KAR-%04d", num);
    }

    private static BigDecimal computeRemainingMetal(BigDecimal metalIssued, BigDecimal metalReceived) {
        return metalIssued.subtract(metalReceived).setScale(3, RoundingMode.HALF_UP);
    }

    private static BigDecimal normalizeWeight(BigDecimal value, String label) {
        if (value == null) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "INVALID_WEIGHT", label + " is required.");
        }
        BigDecimal scaled = value.setScale(3, RoundingMode.HALF_UP);
        if (scaled.compareTo(BigDecimal.ZERO) < 0) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "INVALID_WEIGHT", label + " cannot be negative.");
        }
        return scaled;
    }

    private static String requireNonBlank(String raw, String code, String msg) {
        String t = raw == null ? "" : raw.trim();
        if (t.isEmpty()) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, code, msg);
        }
        return t;
    }

    private static String normalizeStatus(String raw) {
        if (raw == null || raw.isBlank()) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "INVALID_STATUS", "Status is required.");
        }
        String trimmed = raw.trim();
        for (String allowed : ALLOWED_STATUSES) {
            if (allowed.equalsIgnoreCase(trimmed)) {
                return allowed;
            }
        }
        throw new BusinessException(HttpStatus.BAD_REQUEST, "INVALID_STATUS",
            "Status must be one of: Issued, In work, Received, Completed, Closed.");
    }

    private static String resolveIdempotencyKey(String bodyKey, String headerKey) {
        String key = (headerKey != null && !headerKey.isBlank()) ? headerKey : bodyKey;
        if (key == null || key.isBlank()) {
            return null;
        }
        String trimmed = key.trim();
        return trimmed.length() > 100 ? trimmed.substring(0, 100) : trimmed;
    }
}
