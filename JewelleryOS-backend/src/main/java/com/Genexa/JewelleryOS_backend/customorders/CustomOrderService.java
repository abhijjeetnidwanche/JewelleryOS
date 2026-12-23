package com.Genexa.JewelleryOS_backend.customorders;

import com.Genexa.JewelleryOS_backend.common.BusinessException;
import com.Genexa.JewelleryOS_backend.common.ResourceNotFoundException;
import com.Genexa.JewelleryOS_backend.customers.Customer;
import com.Genexa.JewelleryOS_backend.customers.CustomerRepository;
import com.Genexa.JewelleryOS_backend.customorders.CustomOrderDtos.CreateCustomOrderRequest;
import com.Genexa.JewelleryOS_backend.customorders.CustomOrderDtos.CustomOrderDto;
import com.Genexa.JewelleryOS_backend.customorders.CustomOrderDtos.UpdateCustomOrderRequest;
import com.Genexa.JewelleryOS_backend.customorders.CustomOrderDtos.UpdateCustomOrderStatusRequest;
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
public class CustomOrderService {

    public static final Set<String> ALLOWED_STATUSES = Set.of(
        "Quoted", "Advance taken", "In production", "Ready", "Delivered"
    );

    private final CustomOrderRepository orderRepository;
    private final CustomOrderSequenceRepository sequenceRepository;
    private final CustomerRepository customerRepository;

    public CustomOrderService(
        CustomOrderRepository orderRepository,
        CustomOrderSequenceRepository sequenceRepository,
        CustomerRepository customerRepository
    ) {
        this.orderRepository = orderRepository;
        this.sequenceRepository = sequenceRepository;
        this.customerRepository = customerRepository;
    }

    @Transactional(readOnly = true)
    public List<CustomOrderDto> listOrders(TenantPrincipal principal) {
        return orderRepository
            .findByOrganizationIdAndBranchIdOrderByCreatedAtDescIdDesc(
                principal.organizationId(),
                principal.branchId()
            )
            .stream()
            .map(CustomOrderDto::from)
            .toList();
    }

    @Transactional(readOnly = true)
    public CustomOrderDto getById(TenantPrincipal principal, Long orderId) {
        CustomOrder order = orderRepository
            .findByIdAndOrganizationIdAndBranchId(orderId, principal.organizationId(), principal.branchId())
            .orElseThrow(() -> new ResourceNotFoundException("Custom order not found: " + orderId));
        return CustomOrderDto.from(order);
    }

    @Transactional
    public CustomOrderDto createOrder(
        TenantPrincipal principal,
        CreateCustomOrderRequest req,
        String headerIdempotencyKey
    ) {
        String idempotencyKey = resolveIdempotencyKey(req.idempotencyKey(), headerIdempotencyKey);
        if (idempotencyKey != null) {
            Optional<CustomOrder> existing = orderRepository
                .findByOrganizationIdAndIdempotencyKey(principal.organizationId(), idempotencyKey);
            if (existing.isPresent()) {
                return CustomOrderDto.from(existing.get());
            }
        }

        OrderSource source = req.orderSource() != null ? req.orderSource() : OrderSource.OFFLINE;
        String externalOrderId = normalizeOptional(req.externalOrderId());
        if (externalOrderId != null) {
            Optional<CustomOrder> existingExternal = orderRepository
                .findByOrganizationIdAndOrderSourceAndExternalOrderId(principal.organizationId(), source, externalOrderId);
            if (existingExternal.isPresent()) {
                return CustomOrderDto.from(existingExternal.get());
            }
        }

        String rawCustomerName = requireNonBlank(req.customerName(), "INVALID_CUSTOMER", "Customer is required.");
        String designAndMetal = requireNonBlank(req.designAndMetal(), "INVALID_DESIGN", "Design and metal is required.");

        BigDecimal quotedPrice = normalizeMoney(req.quotedPrice(), "Quoted price");
        BigDecimal advanceReceived = req.advanceReceived() == null
            ? BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP)
            : normalizeMoney(req.advanceReceived(), "Advance received");

        if (advanceReceived.compareTo(quotedPrice) > 0) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "INVALID_ADVANCE",
                "Advance received cannot exceed quoted price (" + quotedPrice + ").");
        }
        BigDecimal balanceAmount = quotedPrice.subtract(advanceReceived).setScale(2, RoundingMode.HALF_UP);

        Customer matchedCustomer = resolveExistingCustomer(principal.organizationId(), req.customerId(), rawCustomerName);
        String resolvedCustomerName = matchedCustomer != null ? matchedCustomer.getName() : rawCustomerName;
        Long resolvedCustomerId = matchedCustomer != null ? matchedCustomer.getId() : null;

        String orderNumber = allocateOrderNumber(principal.organizationId());

        if (idempotencyKey != null) {
            Optional<CustomOrder> existingAfterLock = orderRepository
                .findByOrganizationIdAndIdempotencyKey(principal.organizationId(), idempotencyKey);
            if (existingAfterLock.isPresent()) {
                return CustomOrderDto.from(existingAfterLock.get());
            }
        }

        String initialStatus = advanceReceived.compareTo(BigDecimal.ZERO) > 0 ? "Advance taken" : "Quoted";
        Instant now = Instant.now();

        CustomOrder order = new CustomOrder();
        order.setOrganizationId(principal.organizationId());
        order.setBranchId(principal.branchId());
        order.setOrderNumber(orderNumber);
        order.setCustomerId(resolvedCustomerId);
        order.setCustomerName(resolvedCustomerName);
        order.setDesignAndMetal(designAndMetal);
        order.setQuotedPrice(quotedPrice);
        order.setAdvanceReceived(advanceReceived);
        order.setBalanceAmount(balanceAmount);
        order.setPromisedDate(req.promisedDate());
        order.setStatus(initialStatus);
        order.setOrderSource(source);
        order.setExternalOrderId(externalOrderId);
        order.setIdempotencyKey(idempotencyKey);
        order.setCreatedBy(principal.userId());
        order.setCreatedAt(now);
        order.setUpdatedAt(now);

        try {
            return CustomOrderDto.from(orderRepository.saveAndFlush(order));
        } catch (DataIntegrityViolationException ex) {
            if (idempotencyKey != null) {
                Optional<CustomOrder> existing = orderRepository
                    .findByOrganizationIdAndIdempotencyKey(principal.organizationId(), idempotencyKey);
                if (existing.isPresent()) {
                    return CustomOrderDto.from(existing.get());
                }
            }
            if (externalOrderId != null) {
                Optional<CustomOrder> existingExternal = orderRepository
                    .findByOrganizationIdAndOrderSourceAndExternalOrderId(principal.organizationId(), source, externalOrderId);
                if (existingExternal.isPresent()) {
                    return CustomOrderDto.from(existingExternal.get());
                }
            }
            throw ex;
        }
    }

    @Transactional
    public CustomOrderDto updateOrder(
        TenantPrincipal principal,
        Long orderId,
        UpdateCustomOrderRequest req
    ) {
        CustomOrder order = orderRepository
            .findByIdAndOrganizationIdAndBranchId(orderId, principal.organizationId(), principal.branchId())
            .orElseThrow(() -> new ResourceNotFoundException("Custom order not found: " + orderId));

        String rawCustomerName = requireNonBlank(req.customerName(), "INVALID_CUSTOMER", "Customer is required.");
        String designAndMetal = requireNonBlank(req.designAndMetal(), "INVALID_DESIGN", "Design and metal is required.");
        BigDecimal quotedPrice = normalizeMoney(req.quotedPrice(), "Quoted price");
        BigDecimal advanceReceived = normalizeMoney(req.advanceReceived(), "Advance received");

        if (advanceReceived.compareTo(quotedPrice) > 0) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "INVALID_ADVANCE",
                "Advance received cannot exceed quoted price (" + quotedPrice + ").");
        }
        BigDecimal balanceAmount = quotedPrice.subtract(advanceReceived).setScale(2, RoundingMode.HALF_UP);

        Customer matchedCustomer = resolveExistingCustomer(principal.organizationId(), req.customerId(), rawCustomerName);
        String resolvedCustomerName = matchedCustomer != null ? matchedCustomer.getName() : rawCustomerName;
        Long resolvedCustomerId = matchedCustomer != null ? matchedCustomer.getId() : null;

        if (req.status() != null && !req.status().isBlank()) {
            order.setStatus(normalizeStatus(req.status()));
        }

        order.setCustomerId(resolvedCustomerId);
        order.setCustomerName(resolvedCustomerName);
        order.setDesignAndMetal(designAndMetal);
        order.setQuotedPrice(quotedPrice);
        order.setAdvanceReceived(advanceReceived);
        order.setBalanceAmount(balanceAmount);
        order.setPromisedDate(req.promisedDate());
        order.setUpdatedAt(Instant.now());

        return CustomOrderDto.from(orderRepository.save(order));
    }

    @Transactional
    public CustomOrderDto updateStatus(
        TenantPrincipal principal,
        Long orderId,
        UpdateCustomOrderStatusRequest req
    ) {
        String normalized = normalizeStatus(req.status());
        CustomOrder order = orderRepository
            .findByIdAndOrganizationIdAndBranchId(orderId, principal.organizationId(), principal.branchId())
            .orElseThrow(() -> new ResourceNotFoundException("Custom order not found: " + orderId));

        order.setStatus(normalized);
        order.setUpdatedAt(Instant.now());
        return CustomOrderDto.from(orderRepository.save(order));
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

    private String allocateOrderNumber(Long organizationId) {
        CustomOrderSequence seq = sequenceRepository.findByOrganizationIdForUpdate(organizationId)
            .orElseGet(() -> {
                CustomOrderSequence created = new CustomOrderSequence();
                created.setOrganizationId(organizationId);
                created.setNextSeq(1L);
                return sequenceRepository.saveAndFlush(created);
            });
        long num = seq.getNextSeq();
        seq.setNextSeq(num + 1);
        sequenceRepository.save(seq);
        return String.format("CO-%04d", num);
    }

    private static BigDecimal normalizeMoney(BigDecimal value, String label) {
        if (value == null) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "INVALID_AMOUNT", label + " is required.");
        }
        BigDecimal scaled = value.setScale(2, RoundingMode.HALF_UP);
        if (scaled.compareTo(BigDecimal.ZERO) < 0) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "INVALID_AMOUNT", label + " cannot be negative.");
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
            "Status must be one of: Quoted, Advance taken, In production, Ready, Delivered.");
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
