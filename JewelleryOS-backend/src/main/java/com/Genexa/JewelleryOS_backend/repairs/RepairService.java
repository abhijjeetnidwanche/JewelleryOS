package com.Genexa.JewelleryOS_backend.repairs;

import com.Genexa.JewelleryOS_backend.common.BusinessException;
import com.Genexa.JewelleryOS_backend.common.ResourceNotFoundException;
import com.Genexa.JewelleryOS_backend.customers.Customer;
import com.Genexa.JewelleryOS_backend.customers.CustomerRepository;
import com.Genexa.JewelleryOS_backend.repairs.RepairDtos.CreateRepairRequest;
import com.Genexa.JewelleryOS_backend.repairs.RepairDtos.RepairDto;
import com.Genexa.JewelleryOS_backend.repairs.RepairDtos.UpdateRepairStatusRequest;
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
public class RepairService {

    public static final Set<String> ALLOWED_STATUSES = Set.of(
        "Received", "Estimated", "In repair", "Ready", "Delivered"
    );

    private final RepairRepository repairRepository;
    private final RepairSequenceRepository sequenceRepository;
    private final CustomerRepository customerRepository;

    public RepairService(
        RepairRepository repairRepository,
        RepairSequenceRepository sequenceRepository,
        CustomerRepository customerRepository
    ) {
        this.repairRepository = repairRepository;
        this.sequenceRepository = sequenceRepository;
        this.customerRepository = customerRepository;
    }

    @Transactional(readOnly = true)
    public List<RepairDto> listRepairs(TenantPrincipal principal) {
        return repairRepository
            .findByOrganizationIdAndBranchIdOrderByCreatedAtDescIdDesc(
                principal.organizationId(),
                principal.branchId()
            )
            .stream()
            .map(RepairDto::from)
            .toList();
    }

    @Transactional(readOnly = true)
    public RepairDto getById(TenantPrincipal principal, Long repairId) {
        Repair repair = repairRepository
            .findByIdAndOrganizationIdAndBranchId(repairId, principal.organizationId(), principal.branchId())
            .orElseThrow(() -> new ResourceNotFoundException("Repair not found: " + repairId));
        return RepairDto.from(repair);
    }

    @Transactional
    public RepairDto createRepair(
        TenantPrincipal principal,
        CreateRepairRequest req,
        String headerIdempotencyKey
    ) {
        String idempotencyKey = resolveIdempotencyKey(req.idempotencyKey(), headerIdempotencyKey);
        if (idempotencyKey != null) {
            Optional<Repair> existing = repairRepository
                .findByOrganizationIdAndIdempotencyKey(principal.organizationId(), idempotencyKey);
            if (existing.isPresent()) {
                return RepairDto.from(existing.get());
            }
        }

        String rawCustomerName = req.customerName() == null ? "" : req.customerName().trim();
        if (rawCustomerName.isEmpty()) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "INVALID_CUSTOMER", "Customer is required.");
        }

        String itemName = req.itemName() == null ? "" : req.itemName().trim();
        if (itemName.isEmpty()) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "INVALID_ITEM", "Item is required.");
        }

        BigDecimal estimatedAmount = req.estimatedAmount() == null
            ? BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP)
            : req.estimatedAmount().setScale(2, RoundingMode.HALF_UP);
        if (estimatedAmount.compareTo(BigDecimal.ZERO) < 0) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "INVALID_ESTIMATE", "Estimate cannot be negative.");
        }

        Customer matchedCustomer = resolveExistingCustomer(principal.organizationId(), req.customerId(), rawCustomerName);
        String resolvedCustomerName = matchedCustomer != null ? matchedCustomer.getName() : rawCustomerName;
        Long resolvedCustomerId = matchedCustomer != null ? matchedCustomer.getId() : null;

        String repairNumber = allocateRepairNumber(principal.organizationId());

        // Re-check after acquiring sequence lock to serialize concurrent retries with the same key
        if (idempotencyKey != null) {
            Optional<Repair> existingAfterLock = repairRepository
                .findByOrganizationIdAndIdempotencyKey(principal.organizationId(), idempotencyKey);
            if (existingAfterLock.isPresent()) {
                return RepairDto.from(existingAfterLock.get());
            }
        }

        Instant now = Instant.now();
        Repair repair = new Repair();
        repair.setOrganizationId(principal.organizationId());
        repair.setBranchId(principal.branchId());
        repair.setRepairNumber(repairNumber);
        repair.setCustomerId(resolvedCustomerId);
        repair.setCustomerName(resolvedCustomerName);
        repair.setItemName(itemName);
        repair.setIssueInstructions(normalizeOptional(req.issueInstructions()));
        repair.setEstimatedAmount(estimatedAmount);
        repair.setPromisedDate(req.promisedDate());
        repair.setStatus("Received");
        repair.setIdempotencyKey(idempotencyKey);
        repair.setCreatedBy(principal.userId());
        repair.setCreatedAt(now);
        repair.setUpdatedAt(now);

        try {
            return RepairDto.from(repairRepository.saveAndFlush(repair));
        } catch (DataIntegrityViolationException ex) {
            if (idempotencyKey != null) {
                Optional<Repair> existing = repairRepository
                    .findByOrganizationIdAndIdempotencyKey(principal.organizationId(), idempotencyKey);
                if (existing.isPresent()) {
                    return RepairDto.from(existing.get());
                }
            }
            throw ex;
        }
    }

    @Transactional
    public RepairDto updateStatus(
        TenantPrincipal principal,
        Long repairId,
        UpdateRepairStatusRequest req
    ) {
        String normalized = normalizeStatus(req.status());
        Repair repair = repairRepository
            .findByIdAndOrganizationIdAndBranchId(repairId, principal.organizationId(), principal.branchId())
            .orElseThrow(() -> new ResourceNotFoundException("Repair not found: " + repairId));

        repair.setStatus(normalized);
        repair.setUpdatedAt(Instant.now());
        return RepairDto.from(repairRepository.save(repair));
    }

    private Customer resolveExistingCustomer(Long organizationId, Long customerId, String rawCustomerName) {
        if (customerId != null) {
            return customerRepository.findByIdAndOrganizationIdAndActiveTrue(customerId, organizationId)
                .orElseThrow(() -> new ResourceNotFoundException("Customer not found: " + customerId));
        }

        String lower = rawCustomerName.toLowerCase();
        List<Customer> customers = customerRepository
            .findByOrganizationIdAndActiveTrueOrderByWalkInDescNameAsc(organizationId);

        for (Customer c : customers) {
            String displayOption = c.getMobile() != null && !c.getMobile().isBlank()
                ? (c.getName() + " — " + c.getMobile()).toLowerCase()
                : c.getName().toLowerCase();
            if (displayOption.equals(lower) || c.getName().equalsIgnoreCase(rawCustomerName)) {
                return c;
            }
            if (!c.isWalkIn() && c.getMobile() != null && c.getMobile().equalsIgnoreCase(rawCustomerName)) {
                return c;
            }
        }
        return null;
    }

    private String allocateRepairNumber(Long organizationId) {
        RepairSequence seq = sequenceRepository.findByOrganizationIdForUpdate(organizationId)
            .orElseGet(() -> {
                RepairSequence created = new RepairSequence();
                created.setOrganizationId(organizationId);
                created.setNextSeq(1L);
                return sequenceRepository.saveAndFlush(created);
            });
        long num = seq.getNextSeq();
        seq.setNextSeq(num + 1);
        sequenceRepository.save(seq);
        return String.format("REP-%04d", num);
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
            "Status must be one of: Received, Estimated, In repair, Ready, Delivered.");
    }

    private static String normalizeOptional(String s) {
        if (s == null) return null;
        String t = s.trim();
        return t.isEmpty() ? null : t;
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
