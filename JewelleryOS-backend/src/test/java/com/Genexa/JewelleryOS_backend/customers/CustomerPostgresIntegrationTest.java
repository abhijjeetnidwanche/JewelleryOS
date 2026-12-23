package com.Genexa.JewelleryOS_backend.customers;

import static org.junit.jupiter.api.Assertions.*;

import com.Genexa.JewelleryOS_backend.common.BusinessException;
import com.Genexa.JewelleryOS_backend.customers.CustomerDtos.CreateCustomerRequest;
import com.Genexa.JewelleryOS_backend.customers.CustomerDtos.CustomerDto;
import com.Genexa.JewelleryOS_backend.customers.CustomerDtos.FirquiOrderCustomerRequest;
import com.Genexa.JewelleryOS_backend.customers.CustomerDtos.FirquiOrderSyncResponse;
import com.Genexa.JewelleryOS_backend.security.TenantPrincipal;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest
@Transactional
class CustomerPostgresIntegrationTest {

    @Autowired private CustomerService customerService;
    @Autowired private OnlineCustomerSyncService onlineCustomerSyncService;
    @Autowired private CustomerRepository customerRepository;
    @Autowired private CustomerExternalOrderRepository externalOrderRepository;

    private final TenantPrincipal principal = new TenantPrincipal(1L, "admin", "Showroom Admin", 1L, 1L, "ADMIN");

    @Test
    void offlineCustomerSavesToPostgresAndRejectsDuplicateMobileVariants() {
        String mobile = "9811" + String.valueOf(System.nanoTime()).substring(7, 13);
        CustomerDto created = customerService.create(principal, new CreateCustomerRequest(
            "Ananya Kulkarni", "+91 " + mobile.substring(0, 5) + "-" + mobile.substring(5),
            null, null, null
        ));

        assertNotNull(created.id());
        assertEquals("Ananya Kulkarni", created.name());
        assertEquals(mobile, created.mobile());
        assertEquals(CustomerSource.OFFLINE, created.customerSource());

        List<CustomerDto> named = customerService.listNamedCustomers(1L);
        assertTrue(named.stream().anyMatch(c -> c.id().equals(created.id())));
        assertTrue(named.stream().noneMatch(CustomerDto::walkIn));

        BusinessException dupEx = assertThrows(BusinessException.class, () ->
            customerService.create(principal, new CreateCustomerRequest("Another Person", "0" + mobile, null, null, null))
        );
        assertEquals("DUPLICATE_MOBILE", dupEx.getCode());
    }

    @Test
    void onlineFirquiOrdersCreateOnceAndReuseCustomerForMultipleOrders() {
        String mobile = "9722" + String.valueOf(System.nanoTime()).substring(7, 13);
        String extCustomerId = "FQ-CUST-" + System.nanoTime();
        String order1Id = "FQ-ORD-1-" + System.nanoTime();
        String order2Id = "FQ-ORD-2-" + System.nanoTime();

        FirquiOrderSyncResponse first = onlineCustomerSyncService.syncOnlineOrderCustomer(1L, 1L, new FirquiOrderCustomerRequest(
            order1Id, "FQ-1001", extCustomerId, "Kavya Joshi", "+91 " + mobile,
            "kavya@example.com", "Pune", "PLACED", new BigDecimal("45000.00"), Instant.now()
        ));

        assertFalse(first.reusedExistingCustomer());
        assertFalse(first.orderAlreadyLinked());
        assertEquals(CustomerSource.ONLINE, first.customer().customerSource());
        assertEquals(mobile, first.customer().mobile());

        FirquiOrderSyncResponse second = onlineCustomerSyncService.syncOnlineOrderCustomer(1L, 1L, new FirquiOrderCustomerRequest(
            order2Id, "FQ-1002", extCustomerId, "Kavya Joshi", mobile,
            null, null, "CONFIRMED", new BigDecimal("22000.00"), Instant.now()
        ));

        assertTrue(second.reusedExistingCustomer());
        assertFalse(second.orderAlreadyLinked());
        assertEquals(first.customer().id(), second.customer().id());

        FirquiOrderSyncResponse duplicateWebhook = onlineCustomerSyncService.syncOnlineOrderCustomer(1L, 1L, new FirquiOrderCustomerRequest(
            order2Id, "FQ-1002", extCustomerId, "Kavya Joshi", mobile,
            null, null, "SHIPPED", new BigDecimal("22000.00"), Instant.now()
        ));
        assertTrue(duplicateWebhook.orderAlreadyLinked());
        assertEquals(first.customer().id(), duplicateWebhook.customer().id());

        List<CustomerExternalOrder> orders = externalOrderRepository
            .findByOrganizationIdAndCustomerIdOrderByCreatedAtDesc(1L, first.customer().id());
        assertEquals(2, orders.size());
        assertTrue(customerRepository.findByIdAndOrganizationIdAndActiveTrue(first.customer().id(), 1L).isPresent());
    }
}
