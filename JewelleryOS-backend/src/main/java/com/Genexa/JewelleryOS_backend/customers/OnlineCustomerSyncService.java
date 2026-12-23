package com.Genexa.JewelleryOS_backend.customers;

import com.Genexa.JewelleryOS_backend.common.BusinessException;
import com.Genexa.JewelleryOS_backend.common.ResourceNotFoundException;
import com.Genexa.JewelleryOS_backend.customers.CustomerDtos.CustomerDto;
import com.Genexa.JewelleryOS_backend.customers.CustomerDtos.FirquiOrderCustomerRequest;
import com.Genexa.JewelleryOS_backend.customers.CustomerDtos.FirquiOrderSyncResponse;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.Optional;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class OnlineCustomerSyncService {

    public static final String FIRQUI_SOURCE = "FIRQUI";

    private final CustomerRepository customerRepository;
    private final CustomerExternalOrderRepository externalOrderRepository;
    private final CustomerService customerService;

    public OnlineCustomerSyncService(
        CustomerRepository customerRepository,
        CustomerExternalOrderRepository externalOrderRepository,
        CustomerService customerService
    ) {
        this.customerRepository = customerRepository;
        this.externalOrderRepository = externalOrderRepository;
        this.customerService = customerService;
    }

    /**
     * Records or reuses an ONLINE customer from a Firqui Jewels order and links the order idempotently.
     */
    @Transactional
    public FirquiOrderSyncResponse syncOnlineOrderCustomer(
        Long organizationId,
        Long branchId,
        FirquiOrderCustomerRequest req
    ) {
        String externalOrderId = req.externalOrderId().trim();
        String externalOrderNumber = CustomerService.normalizeOptional(req.externalOrderNumber());
        String externalCustomerId = CustomerService.normalizeOptional(req.externalCustomerId());
        String name = req.customerName().trim();
        String mobile = CustomerService.normalizeMobile(req.mobile());
        if (mobile == null) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "INVALID_MOBILE", "Mobile number is required.");
        }
        String email = CustomerService.normalizeOptional(req.email());
        String address = CustomerService.normalizeOptional(req.address());
        String orderStatus = CustomerService.normalizeOptional(req.orderStatus());
        Instant now = Instant.now();

        Optional<CustomerExternalOrder> existingOrderLink = externalOrderRepository
            .findByOrganizationIdAndExternalSourceAndExternalOrderId(organizationId, FIRQUI_SOURCE, externalOrderId);
        if (existingOrderLink.isPresent()) {
            CustomerExternalOrder link = existingOrderLink.get();
            Customer linkedCustomer = customerRepository.findByIdAndOrganizationIdAndActiveTrue(link.getCustomerId(), organizationId)
                .orElseThrow(() -> new ResourceNotFoundException("Linked customer not found: " + link.getCustomerId()));
            if (orderStatus != null && !orderStatus.equals(link.getOrderStatus())) {
                link.setOrderStatus(orderStatus);
                link.setUpdatedAt(now);
                externalOrderRepository.save(link);
            }
            return new FirquiOrderSyncResponse(
                CustomerDto.from(linkedCustomer),
                link.getId(),
                link.getExternalOrderId(),
                true,
                true
            );
        }

        Optional<Customer> existingCustomerOpt = Optional.empty();
        if (externalCustomerId != null) {
            existingCustomerOpt = customerRepository.findByOrganizationIdAndExternalSourceAndExternalCustomerId(
                organizationId, FIRQUI_SOURCE, externalCustomerId);
        }
        if (existingCustomerOpt.isEmpty()) {
            existingCustomerOpt = customerService.findByMobileVariants(organizationId, mobile);
        }

        boolean reusedExisting = existingCustomerOpt.isPresent();
        Customer customer;
        if (reusedExisting) {
            customer = existingCustomerOpt.get();
            boolean changed = false;
            if (!customer.isActive()) {
                customer.setActive(true);
                changed = true;
            }
            if (externalCustomerId != null && (customer.getExternalCustomerId() == null || customer.getExternalCustomerId().isBlank())) {
                customer.setExternalSource(FIRQUI_SOURCE);
                customer.setExternalCustomerId(externalCustomerId);
                changed = true;
            }
            if ((customer.getEmail() == null || customer.getEmail().isBlank()) && email != null) {
                customer.setEmail(email);
                changed = true;
            }
            if ((customer.getAddress() == null || customer.getAddress().isBlank()) && address != null) {
                customer.setAddress(address);
                changed = true;
            }
            if (changed) {
                customer.setUpdatedAt(now);
                customer = customerRepository.save(customer);
            }
        } else {
            Customer created = new Customer();
            created.setOrganizationId(organizationId);
            created.setBranchId(branchId);
            created.setName(name);
            created.setMobile(mobile);
            created.setEmail(email);
            created.setAddress(address);
            created.setBalance(BigDecimal.ZERO);
            created.setTotalSpent(BigDecimal.ZERO);
            created.setWalkIn(false);
            created.setCustomerSource(CustomerSource.ONLINE);
            created.setExternalSource(FIRQUI_SOURCE);
            created.setExternalCustomerId(externalCustomerId);
            created.setActive(true);
            created.setCreatedAt(now);
            created.setUpdatedAt(now);
            customer = customerRepository.saveAndFlush(created);
        }

        CustomerExternalOrder orderLink = new CustomerExternalOrder();
        orderLink.setOrganizationId(organizationId);
        orderLink.setCustomerId(customer.getId());
        orderLink.setExternalSource(FIRQUI_SOURCE);
        orderLink.setExternalOrderId(externalOrderId);
        orderLink.setExternalOrderNumber(externalOrderNumber);
        orderLink.setExternalCustomerId(externalCustomerId);
        orderLink.setOrderStatus(orderStatus == null ? "PLACED" : orderStatus);
        orderLink.setOrderTotal(req.orderTotal());
        orderLink.setOrderedAt(req.orderedAt() == null ? now : req.orderedAt());
        orderLink.setCreatedAt(now);
        orderLink.setUpdatedAt(now);
        CustomerExternalOrder savedLink = externalOrderRepository.saveAndFlush(orderLink);

        return new FirquiOrderSyncResponse(
            CustomerDto.from(customer),
            savedLink.getId(),
            savedLink.getExternalOrderId(),
            reusedExisting,
            false
        );
    }
}
