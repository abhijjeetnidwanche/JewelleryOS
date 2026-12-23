package com.Genexa.JewelleryOS_backend.customers;

import com.Genexa.JewelleryOS_backend.common.BusinessException;
import com.Genexa.JewelleryOS_backend.common.ResourceNotFoundException;
import com.Genexa.JewelleryOS_backend.customers.CustomerDtos.CreateCustomerRequest;
import com.Genexa.JewelleryOS_backend.customers.CustomerDtos.CustomerDto;
import com.Genexa.JewelleryOS_backend.security.TenantPrincipal;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class CustomerService {

    private final CustomerRepository customerRepository;

    public CustomerService(CustomerRepository customerRepository) {
        this.customerRepository = customerRepository;
    }

    @Transactional(readOnly = true)
    public List<CustomerDto> listAll(Long organizationId) {
        return customerRepository.findByOrganizationIdAndActiveTrueOrderByWalkInDescNameAsc(organizationId)
            .stream().map(CustomerDto::from).toList();
    }

    @Transactional(readOnly = true)
    public List<CustomerDto> listNamedCustomers(Long organizationId) {
        return customerRepository.findByOrganizationIdAndActiveTrueAndWalkInFalseOrderByCreatedAtDescIdDesc(organizationId)
            .stream().map(CustomerDto::from).toList();
    }

    @Transactional(readOnly = true)
    public List<CustomerDto> search(Long organizationId, String query) {
        String q = query == null ? "" : query.trim();
        if (q.isEmpty()) {
            return listAll(organizationId);
        }
        return customerRepository.searchByNameOrMobile(organizationId, q)
            .stream().map(CustomerDto::from).toList();
    }

    @Transactional(readOnly = true)
    public CustomerDto getById(Long organizationId, Long customerId) {
        Customer c = requireCustomer(organizationId, customerId);
        return CustomerDto.from(c);
    }

    @Transactional(readOnly = true)
    public Customer requireCustomer(Long organizationId, Long customerId) {
        return customerRepository.findByIdAndOrganizationIdAndActiveTrue(customerId, organizationId)
            .orElseThrow(() -> new ResourceNotFoundException("Customer not found: " + customerId));
    }

    @Transactional
    public Customer resolveOrCreateWalkIn(TenantPrincipal principal, Long customerId, Boolean walkInFlag) {
        if (customerId != null) {
            return requireCustomer(principal.organizationId(), customerId);
        }
        if (Boolean.TRUE.equals(walkInFlag) || customerId == null) {
            return customerRepository.findFirstByOrganizationIdAndWalkInTrueAndActiveTrue(principal.organizationId())
                .orElseGet(() -> {
                    Customer walkIn = new Customer();
                    walkIn.setOrganizationId(principal.organizationId());
                    walkIn.setBranchId(principal.branchId());
                    walkIn.setName("Walk-in Customer");
                    walkIn.setWalkIn(true);
                    walkIn.setCustomerSource(CustomerSource.OFFLINE);
                    walkIn.setBalance(BigDecimal.ZERO);
                    walkIn.setTotalSpent(BigDecimal.ZERO);
                    return customerRepository.save(walkIn);
                });
        }
        throw new ResourceNotFoundException("Customer is required");
    }

    @Transactional
    public CustomerDto create(TenantPrincipal principal, CreateCustomerRequest req) {
        String name = req.name().trim();
        String mobile = normalizeMobile(req.mobile());
        String email = normalizeOptional(req.email());
        String address = normalizeOptional(req.address());
        String gstin = normalizeOptional(req.gstin());
        if (gstin != null) {
            gstin = gstin.toUpperCase();
        }

        if (mobile != null && findByMobileVariants(principal.organizationId(), mobile).isPresent()) {
            throw new BusinessException(HttpStatus.CONFLICT, "DUPLICATE_MOBILE",
                "A customer with mobile number " + mobile + " already exists.");
        }

        Instant now = Instant.now();
        Customer customer = new Customer();
        customer.setOrganizationId(principal.organizationId());
        customer.setBranchId(principal.branchId());
        customer.setName(name);
        customer.setMobile(mobile);
        customer.setEmail(email);
        customer.setAddress(address);
        customer.setGstin(gstin);
        customer.setBalance(BigDecimal.ZERO);
        customer.setTotalSpent(BigDecimal.ZERO);
        customer.setWalkIn(false);
        customer.setCustomerSource(CustomerSource.OFFLINE);
        customer.setActive(true);
        customer.setCreatedAt(now);
        customer.setUpdatedAt(now);

        try {
            return CustomerDto.from(customerRepository.saveAndFlush(customer));
        } catch (DataIntegrityViolationException ex) {
            throw new BusinessException(HttpStatus.CONFLICT, "DUPLICATE_MOBILE",
                "A customer with mobile number " + mobile + " already exists.");
        }
    }

    public Optional<Customer> findByMobileVariants(Long organizationId, String normalizedMobile) {
        if (normalizedMobile == null) {
            return Optional.empty();
        }
        Set<String> variants = new LinkedHashSet<>();
        variants.add(normalizedMobile);
        if (normalizedMobile.matches("^\\d{10}$")) {
            variants.add("0" + normalizedMobile);
            variants.add("+91" + normalizedMobile);
        }
        return customerRepository.findFirstByOrganizationIdAndMobileIn(organizationId, variants);
    }

    static String normalizeMobile(String raw) {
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
            throw new BusinessException(HttpStatus.BAD_REQUEST, "INVALID_MOBILE",
                "Mobile number must be 8 to 15 digits.");
        }
        return cleaned;
    }

    static String normalizeOptional(String s) {
        if (s == null) return null;
        String t = s.trim();
        return t.isEmpty() ? null : t;
    }
}
