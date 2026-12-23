package com.Genexa.JewelleryOS_backend.customorders;

import static org.junit.jupiter.api.Assertions.*;

import com.Genexa.JewelleryOS_backend.common.BusinessException;
import com.Genexa.JewelleryOS_backend.customers.CustomerRepository;
import com.Genexa.JewelleryOS_backend.customorders.CustomOrderDtos.CreateCustomOrderRequest;
import com.Genexa.JewelleryOS_backend.customorders.CustomOrderDtos.CustomOrderDto;
import com.Genexa.JewelleryOS_backend.customorders.CustomOrderDtos.UpdateCustomOrderRequest;
import com.Genexa.JewelleryOS_backend.customorders.CustomOrderDtos.UpdateCustomOrderStatusRequest;
import com.Genexa.JewelleryOS_backend.security.TenantPrincipal;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest
@Transactional
class CustomOrderPostgresIntegrationTest {

    @Autowired private CustomOrderService orderService;
    @Autowired private CustomOrderRepository orderRepository;
    @Autowired private CustomerRepository customerRepository;

    private final TenantPrincipal principal = new TenantPrincipal(1L, "admin", "Showroom Admin", 1L, 1L, "ADMIN");

    @Test
    void createsEditsUpdatesStatusComputesBalanceAndSupportsFirquiSourceMetadata() {
        long customerCountBefore = customerRepository.count();
        String key = "ord-int-" + System.nanoTime();

        CreateCustomOrderRequest req = new CreateCustomOrderRequest(
            null,
            "Priya Patel — 9819223344",
            "18K Custom Solitaire Pendant",
            new BigDecimal("85000.00"),
            new BigDecimal("25000.00"),
            LocalDate.of(2026, 12, 31),
            null,
            null,
            null
        );

        CustomOrderDto created = orderService.createOrder(principal, req, key);
        assertNotNull(created.id());
        assertTrue(created.orderNumber().startsWith("CO-"));
        assertEquals(3L, created.customerId());
        assertEquals("Priya Patel", created.customerName());
        assertEquals(new BigDecimal("85000.00"), created.quotedPrice());
        assertEquals(new BigDecimal("25000.00"), created.advanceReceived());
        assertEquals(new BigDecimal("60000.00"), created.balanceAmount());
        assertEquals("Advance taken", created.status());
        assertEquals(OrderSource.OFFLINE, created.orderSource());

        // No duplicate customer created
        assertEquals(customerCountBefore, customerRepository.count());

        // Idempotent retry returns same order
        CustomOrderDto retried = orderService.createOrder(principal, req, key);
        assertEquals(created.id(), retried.id());

        // Edit order recalculates balance
        CustomOrderDto edited = orderService.updateOrder(principal, created.id(), new UpdateCustomOrderRequest(
            3L,
            "Priya Patel",
            "18K Custom Solitaire Pendant + Chain",
            new BigDecimal("92000.00"),
            new BigDecimal("42000.00"),
            LocalDate.of(2027, 1, 5),
            "In production"
        ));
        assertEquals(new BigDecimal("50000.00"), edited.balanceAmount());
        assertEquals("In production", edited.status());

        // Status update persists
        CustomOrderDto ready = orderService.updateStatus(principal, created.id(), new UpdateCustomOrderStatusRequest("Ready"));
        assertEquals("Ready", ready.status());

        // Advance > Quoted rejected
        BusinessException advEx = assertThrows(BusinessException.class, () ->
            orderService.createOrder(principal, new CreateCustomOrderRequest(
                3L, "Priya Patel", "Ring", new BigDecimal("10000.00"), new BigDecimal("12000.00"),
                null, null, null, null
            ), null)
        );
        assertEquals("INVALID_ADVANCE", advEx.getCode());

        // Future FIRQUI custom order source + externalOrderId deduplication
        String extOrderId = "FQ-CUSTOM-" + System.nanoTime();
        CustomOrderDto firqui1 = orderService.createOrder(principal, new CreateCustomOrderRequest(
            null, "Online Custom Buyer", "22K Engraved Kada",
            new BigDecimal("75000.00"), new BigDecimal("15000.00"),
            LocalDate.of(2027, 1, 10), OrderSource.FIRQUI, extOrderId, null
        ), null);
        CustomOrderDto firqui2 = orderService.createOrder(principal, new CreateCustomOrderRequest(
            null, "Online Custom Buyer", "22K Engraved Kada",
            new BigDecimal("75000.00"), new BigDecimal("15000.00"),
            LocalDate.of(2027, 1, 10), OrderSource.FIRQUI, extOrderId, null
        ), null);
        assertEquals(OrderSource.FIRQUI, firqui1.orderSource());
        assertEquals(extOrderId, firqui1.externalOrderId());
        assertEquals(firqui1.id(), firqui2.id());

        List<CustomOrderDto> list = orderService.listOrders(principal);
        assertTrue(list.stream().anyMatch(o -> o.id().equals(created.id())));
        assertTrue(orderRepository.findById(created.id()).isPresent());
    }
}
