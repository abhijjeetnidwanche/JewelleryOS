package com.Genexa.JewelleryOS_backend.suppliers;

import com.Genexa.JewelleryOS_backend.common.BusinessException;
import com.Genexa.JewelleryOS_backend.common.ResourceNotFoundException;
import com.Genexa.JewelleryOS_backend.security.TenantPrincipal;
import com.Genexa.JewelleryOS_backend.suppliers.SupplierDtos.CreateSupplierRequest;
import com.Genexa.JewelleryOS_backend.suppliers.SupplierDtos.RecordSupplierPaymentRequest;
import com.Genexa.JewelleryOS_backend.suppliers.SupplierDtos.SupplierDto;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Pattern;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class SupplierService {

    private static final Pattern GSTIN_PATTERN =
        Pattern.compile("^[0-9]{2}[A-Z]{5}[0-9]{4}[A-Z][1-9A-Z]Z[0-9A-Z]$");

    private final SupplierRepository supplierRepository;

    public SupplierService(SupplierRepository supplierRepository) {
        this.supplierRepository = supplierRepository;
    }

    @Transactional(readOnly = true)
    public List<SupplierDto> listSuppliers(Long organizationId) {
        return supplierRepository
            .findByOrganizationIdAndActiveTrueOrderByCreatedAtDescIdDesc(organizationId)
            .stream()
            .map(SupplierDto::from)
            .toList();
    }

    @Transactional(readOnly = true)
    public SupplierDto getById(Long organizationId, Long supplierId) {
        Supplier supplier = supplierRepository
            .findByIdAndOrganizationIdAndActiveTrue(supplierId, organizationId)
            .orElseThrow(() -> new ResourceNotFoundException("Supplier not found: " + supplierId));
        return SupplierDto.from(supplier);
    }

    @Transactional
    public SupplierDto create(
        TenantPrincipal principal,
        CreateSupplierRequest req,
        String headerIdempotencyKey
    ) {
        String idempotencyKey = resolveIdempotencyKey(req.idempotencyKey(), headerIdempotencyKey);
        if (idempotencyKey != null) {
            Optional<Supplier> existing = supplierRepository
                .findByOrganizationIdAndIdempotencyKey(principal.organizationId(), idempotencyKey);
            if (existing.isPresent()) {
                return SupplierDto.from(existing.get());
            }
        }

        String name = req.name().trim();
        String phone = normalizePhone(req.phone());
        String gstin = normalizeGstin(req.gstin());

        if (supplierRepository
                .findByOrganizationIdAndNameIgnoreCaseAndActiveTrue(principal.organizationId(), name)
                .isPresent()) {
            throw new BusinessException(HttpStatus.CONFLICT, "DUPLICATE_SUPPLIER",
                "A supplier named '" + name + "' already exists.");
        }

        if (phone != null && findByPhoneVariants(principal.organizationId(), phone).isPresent()) {
            throw new BusinessException(HttpStatus.CONFLICT, "DUPLICATE_SUPPLIER_PHONE",
                "A supplier with phone number " + phone + " already exists.");
        }

        if (gstin != null && supplierRepository
                .findByOrganizationIdAndGstinIgnoreCaseAndActiveTrue(principal.organizationId(), gstin)
                .isPresent()) {
            throw new BusinessException(HttpStatus.CONFLICT, "DUPLICATE_SUPPLIER_GSTIN",
                "A supplier with GSTIN " + gstin + " already exists.");
        }

        Instant now = Instant.now();
        Supplier supplier = new Supplier();
        supplier.setOrganizationId(principal.organizationId());
        supplier.setBranchId(principal.branchId());
        supplier.setName(name);
        supplier.setPhone(phone);
        supplier.setGstin(gstin);
        supplier.setBalanceDue(BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP));
        supplier.setIdempotencyKey(idempotencyKey);
        supplier.setActive(true);
        supplier.setCreatedAt(now);
        supplier.setUpdatedAt(now);

        try {
            return SupplierDto.from(supplierRepository.saveAndFlush(supplier));
        } catch (DataIntegrityViolationException ex) {
            if (idempotencyKey != null) {
                Optional<Supplier> existing = supplierRepository
                    .findByOrganizationIdAndIdempotencyKey(principal.organizationId(), idempotencyKey);
                if (existing.isPresent()) {
                    return SupplierDto.from(existing.get());
                }
            }
            throw new BusinessException(HttpStatus.CONFLICT, "DUPLICATE_SUPPLIER",
                "A supplier with these details already exists.");
        }
    }

    @Transactional
    public SupplierDto recordPayment(
        TenantPrincipal principal,
        Long supplierId,
        RecordSupplierPaymentRequest req
    ) {
        Supplier supplier = supplierRepository
            .findByIdForUpdate(principal.organizationId(), supplierId)
            .orElseThrow(() -> new ResourceNotFoundException("Supplier not found: " + supplierId));

        BigDecimal amount = req.amount().setScale(2, RoundingMode.HALF_UP);
        if (amount.compareTo(BigDecimal.ZERO) <= 0) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "INVALID_AMOUNT",
                "Payment amount must be greater than zero.");
        }

        supplier.setBalanceDue(supplier.getBalanceDue().subtract(amount).setScale(2, RoundingMode.HALF_UP));
        supplier.setUpdatedAt(Instant.now());
        return SupplierDto.from(supplierRepository.save(supplier));
    }

    private Optional<Supplier> findByPhoneVariants(Long organizationId, String normalizedPhone) {
        Set<String> variants = new LinkedHashSet<>();
        variants.add(normalizedPhone);
        if (normalizedPhone.matches("^\\d{10}$")) {
            variants.add("0" + normalizedPhone);
            variants.add("+91" + normalizedPhone);
        }
        return supplierRepository.findFirstByOrganizationIdAndPhoneInAndActiveTrue(organizationId, variants);
    }

    static String normalizePhone(String raw) {
        if (raw == null) {
            return null;
        }
        String trimmed = raw.trim();
        if (trimmed.isEmpty()) {
            return null;
        }
        String cleaned = trimmed.replaceAll("[\\s\\-()]+", "");
        if (cleaned.matches("^\\+91\\d{10}$")) {
            cleaned = cleaned.substring(3);
        } else if (cleaned.matches("^0\\d{10}$")) {
            cleaned = cleaned.substring(1);
        }
        if (!cleaned.matches("^\\+?[0-9]{8,15}$")) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "INVALID_PHONE",
                "Phone number must be 8 to 15 digits.");
        }
        return cleaned;
    }

    static String normalizeGstin(String raw) {
        if (raw == null) {
            return null;
        }
        String cleaned = raw.trim().toUpperCase(Locale.ROOT);
        if (cleaned.isEmpty()) {
            return null;
        }
        if (!GSTIN_PATTERN.matcher(cleaned).matches()) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "INVALID_GSTIN",
                "GSTIN must be a valid 15-character GSTIN (e.g. 27AABCM1234F1Z5).");
        }
        return cleaned;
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
