package com.Genexa.JewelleryOS_backend.goldschemes;

import com.Genexa.JewelleryOS_backend.common.BusinessException;
import com.Genexa.JewelleryOS_backend.common.ResourceNotFoundException;
import com.Genexa.JewelleryOS_backend.customers.Customer;
import com.Genexa.JewelleryOS_backend.customers.CustomerRepository;
import com.Genexa.JewelleryOS_backend.goldschemes.GoldSchemeDtos.CreateGoldSchemeRequest;
import com.Genexa.JewelleryOS_backend.goldschemes.GoldSchemeDtos.GoldSchemeDto;
import com.Genexa.JewelleryOS_backend.goldschemes.GoldSchemeDtos.UpdateGoldSchemeRequest;
import com.Genexa.JewelleryOS_backend.goldschemes.GoldSchemeDtos.UpdateInstalmentsRequest;
import com.Genexa.JewelleryOS_backend.security.TenantPrincipal;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class GoldSchemeService {

    public static final String STATUS_ACTIVE = "Active";
    public static final String STATUS_COMPLETED = "Completed";

    private final GoldSchemeRepository schemeRepository;
    private final GoldSchemeSequenceRepository sequenceRepository;
    private final CustomerRepository customerRepository;

    public GoldSchemeService(
        GoldSchemeRepository schemeRepository,
        GoldSchemeSequenceRepository sequenceRepository,
        CustomerRepository customerRepository
    ) {
        this.schemeRepository = schemeRepository;
        this.sequenceRepository = sequenceRepository;
        this.customerRepository = customerRepository;
    }

    @Transactional(readOnly = true)
    public List<GoldSchemeDto> listSchemes(TenantPrincipal principal) {
        return schemeRepository
            .findByOrganizationIdAndBranchIdOrderByCreatedAtDescIdDesc(
                principal.organizationId(),
                principal.branchId()
            )
            .stream()
            .map(GoldSchemeDto::from)
            .toList();
    }

    @Transactional(readOnly = true)
    public GoldSchemeDto getById(TenantPrincipal principal, Long schemeId) {
        return GoldSchemeDto.from(findScheme(principal, schemeId));
    }

    @Transactional
    public GoldSchemeDto createScheme(
        TenantPrincipal principal,
        CreateGoldSchemeRequest req,
        String headerIdempotencyKey
    ) {
        String idempotencyKey = resolveIdempotencyKey(req.idempotencyKey(), headerIdempotencyKey);
        if (idempotencyKey != null) {
            Optional<GoldScheme> existing = schemeRepository
                .findByOrganizationIdAndIdempotencyKey(principal.organizationId(), idempotencyKey);
            if (existing.isPresent()) {
                return GoldSchemeDto.from(existing.get());
            }
        }

        String rawCustomerName = requireNonBlank(req.customerName(), "INVALID_CUSTOMER", "Customer is required.");
        String planName = requireNonBlank(req.planName(), "INVALID_PLAN", "Plan name is required.");
        BigDecimal monthlyInstalment = normalizeMonthlyInstalment(req.monthlyInstalment());
        int totalInstalments = validateTotalInstalments(req.totalInstalments());
        int instalmentsPaid = validateInstalmentsPaid(req.instalmentsPaid() == null ? 0 : req.instalmentsPaid(), totalInstalments);

        Customer matchedCustomer = resolveExistingCustomer(principal.organizationId(), req.customerId(), rawCustomerName);
        String resolvedCustomerName = matchedCustomer != null ? matchedCustomer.getName() : rawCustomerName;
        Long resolvedCustomerId = matchedCustomer != null ? matchedCustomer.getId() : null;

        String schemeNumber = allocateSchemeNumber(principal.organizationId());

        if (idempotencyKey != null) {
            Optional<GoldScheme> existingAfterLock = schemeRepository
                .findByOrganizationIdAndIdempotencyKey(principal.organizationId(), idempotencyKey);
            if (existingAfterLock.isPresent()) {
                return GoldSchemeDto.from(existingAfterLock.get());
            }
        }

        Instant now = Instant.now();
        GoldScheme scheme = new GoldScheme();
        scheme.setOrganizationId(principal.organizationId());
        scheme.setBranchId(principal.branchId());
        scheme.setSchemeNumber(schemeNumber);
        scheme.setCustomerId(resolvedCustomerId);
        scheme.setCustomerName(resolvedCustomerName);
        scheme.setPlanName(planName);
        applyCalculations(scheme, monthlyInstalment, instalmentsPaid, totalInstalments);
        scheme.setIdempotencyKey(idempotencyKey);
        scheme.setCreatedBy(principal.userId());
        scheme.setCreatedAt(now);
        scheme.setUpdatedAt(now);

        try {
            return GoldSchemeDto.from(schemeRepository.saveAndFlush(scheme));
        } catch (DataIntegrityViolationException ex) {
            if (idempotencyKey != null) {
                Optional<GoldScheme> existing = schemeRepository
                    .findByOrganizationIdAndIdempotencyKey(principal.organizationId(), idempotencyKey);
                if (existing.isPresent()) {
                    return GoldSchemeDto.from(existing.get());
                }
            }
            throw ex;
        }
    }

    @Transactional
    public GoldSchemeDto updateScheme(
        TenantPrincipal principal,
        Long schemeId,
        UpdateGoldSchemeRequest req
    ) {
        GoldScheme scheme = findScheme(principal, schemeId);

        String rawCustomerName = requireNonBlank(req.customerName(), "INVALID_CUSTOMER", "Customer is required.");
        String planName = requireNonBlank(req.planName(), "INVALID_PLAN", "Plan name is required.");
        BigDecimal monthlyInstalment = normalizeMonthlyInstalment(req.monthlyInstalment());
        int totalInstalments = validateTotalInstalments(req.totalInstalments());
        int instalmentsPaid = validateInstalmentsPaid(req.instalmentsPaid(), totalInstalments);

        Customer matchedCustomer = resolveExistingCustomer(principal.organizationId(), req.customerId(), rawCustomerName);
        String resolvedCustomerName = matchedCustomer != null ? matchedCustomer.getName() : rawCustomerName;
        Long resolvedCustomerId = matchedCustomer != null ? matchedCustomer.getId() : null;

        scheme.setCustomerId(resolvedCustomerId);
        scheme.setCustomerName(resolvedCustomerName);
        scheme.setPlanName(planName);
        applyCalculations(scheme, monthlyInstalment, instalmentsPaid, totalInstalments);
        scheme.setUpdatedAt(Instant.now());

        return GoldSchemeDto.from(schemeRepository.save(scheme));
    }

    @Transactional
    public GoldSchemeDto updateInstalments(
        TenantPrincipal principal,
        Long schemeId,
        UpdateInstalmentsRequest req
    ) {
        GoldScheme scheme = findScheme(principal, schemeId);
        int instalmentsPaid = validateInstalmentsPaid(req.instalmentsPaid(), scheme.getTotalInstalments());

        applyCalculations(scheme, scheme.getMonthlyInstalment(), instalmentsPaid, scheme.getTotalInstalments());
        scheme.setUpdatedAt(Instant.now());

        return GoldSchemeDto.from(schemeRepository.save(scheme));
    }

    private GoldScheme findScheme(TenantPrincipal principal, Long schemeId) {
        return schemeRepository
            .findByIdAndOrganizationIdAndBranchId(schemeId, principal.organizationId(), principal.branchId())
            .orElseThrow(() -> new ResourceNotFoundException("Gold scheme not found: " + schemeId));
    }

    private static void applyCalculations(
        GoldScheme scheme,
        BigDecimal monthlyInstalment,
        int instalmentsPaid,
        int totalInstalments
    ) {
        int remainingInstalments = totalInstalments - instalmentsPaid;
        BigDecimal totalSchemeAmount = monthlyInstalment
            .multiply(BigDecimal.valueOf(totalInstalments))
            .setScale(2, RoundingMode.HALF_UP);
        BigDecimal totalPaidAmount = monthlyInstalment
            .multiply(BigDecimal.valueOf(instalmentsPaid))
            .setScale(2, RoundingMode.HALF_UP);
        BigDecimal remainingBalance = totalSchemeAmount
            .subtract(totalPaidAmount)
            .setScale(2, RoundingMode.HALF_UP);
        String status = instalmentsPaid == totalInstalments ? STATUS_COMPLETED : STATUS_ACTIVE;

        scheme.setMonthlyInstalment(monthlyInstalment);
        scheme.setInstalmentsPaid(instalmentsPaid);
        scheme.setTotalInstalments(totalInstalments);
        scheme.setRemainingInstalments(remainingInstalments);
        scheme.setTotalSchemeAmount(totalSchemeAmount);
        scheme.setTotalPaidAmount(totalPaidAmount);
        scheme.setRemainingBalance(remainingBalance);
        scheme.setStatus(status);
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

    private String allocateSchemeNumber(Long organizationId) {
        GoldSchemeSequence seq = sequenceRepository.findByOrganizationIdForUpdate(organizationId)
            .orElseGet(() -> {
                GoldSchemeSequence created = new GoldSchemeSequence();
                created.setOrganizationId(organizationId);
                created.setNextSeq(1L);
                return sequenceRepository.saveAndFlush(created);
            });
        long num = seq.getNextSeq();
        seq.setNextSeq(num + 1);
        sequenceRepository.save(seq);
        return String.format("SCH-%04d", num);
    }

    private static BigDecimal normalizeMonthlyInstalment(BigDecimal value) {
        if (value == null) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "INVALID_INSTALMENT",
                "Monthly instalment is required.");
        }
        BigDecimal scaled = value.setScale(2, RoundingMode.HALF_UP);
        if (scaled.compareTo(BigDecimal.ZERO) <= 0) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "INVALID_INSTALMENT",
                "Monthly instalment must be greater than zero.");
        }
        return scaled;
    }

    private static int validateTotalInstalments(Integer totalInstalments) {
        if (totalInstalments == null || totalInstalments <= 0) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "INVALID_TOTAL_INSTALMENTS",
                "Total instalments must be greater than zero.");
        }
        return totalInstalments;
    }

    private static int validateInstalmentsPaid(Integer instalmentsPaid, int totalInstalments) {
        if (instalmentsPaid == null || instalmentsPaid < 0) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "INVALID_INSTALMENTS_PAID",
                "Instalments paid cannot be negative.");
        }
        if (instalmentsPaid > totalInstalments) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "INVALID_INSTALMENTS_PAID",
                "Instalments paid cannot exceed total instalments (" + totalInstalments + ").");
        }
        return instalmentsPaid;
    }

    private static String requireNonBlank(String raw, String code, String msg) {
        String t = raw == null ? "" : raw.trim();
        if (t.isEmpty()) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, code, msg);
        }
        return t;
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
