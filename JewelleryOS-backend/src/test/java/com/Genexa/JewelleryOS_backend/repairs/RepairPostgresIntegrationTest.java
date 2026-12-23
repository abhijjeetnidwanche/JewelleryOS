package com.Genexa.JewelleryOS_backend.repairs;

import static org.junit.jupiter.api.Assertions.*;

import com.Genexa.JewelleryOS_backend.common.BusinessException;
import com.Genexa.JewelleryOS_backend.customers.CustomerRepository;
import com.Genexa.JewelleryOS_backend.repairs.RepairDtos.CreateRepairRequest;
import com.Genexa.JewelleryOS_backend.repairs.RepairDtos.RepairDto;
import com.Genexa.JewelleryOS_backend.repairs.RepairDtos.UpdateRepairStatusRequest;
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
class RepairPostgresIntegrationTest {

    @Autowired private RepairService repairService;
    @Autowired private RepairRepository repairRepository;
    @Autowired private CustomerRepository customerRepository;

    private final TenantPrincipal principal = new TenantPrincipal(1L, "admin", "Showroom Admin", 1L, 1L, "ADMIN");

    @Test
    void createsListsUpdatesRepairsAssociatesExistingCustomerAndPreventsDuplicates() {
        long customerCountBefore = customerRepository.count();
        String key = "rep-int-" + System.nanoTime();

        CreateRepairRequest req = new CreateRepairRequest(
            null,
            "Aarav Sharma — 9820112233",
            "22K Temple Bangle",
            "Re-polish and tighten screw clasp",
            new BigDecimal("1850.50"),
            LocalDate.of(2026, 12, 30),
            null
        );

        RepairDto created = repairService.createRepair(principal, req, key);
        assertNotNull(created.id());
        assertTrue(created.repairNumber().startsWith("REP-"));
        assertEquals(2L, created.customerId());
        assertEquals("Aarav Sharma", created.customerName());
        assertEquals("22K Temple Bangle", created.itemName());
        assertEquals(new BigDecimal("1850.50"), created.estimatedAmount());
        assertEquals("Received", created.status());

        // No duplicate customer record created
        assertEquals(customerCountBefore, customerRepository.count());

        // Idempotent retry returns the exact same repair without creating a duplicate
        RepairDto retried = repairService.createRepair(principal, req, key);
        assertEquals(created.id(), retried.id());
        assertEquals(created.repairNumber(), retried.repairNumber());

        // Fetch by ID and list
        RepairDto fetched = repairService.getById(principal, created.id());
        assertEquals(created.repairNumber(), fetched.repairNumber());

        List<RepairDto> all = repairService.listRepairs(principal);
        assertTrue(all.stream().anyMatch(r -> r.id().equals(created.id())));

        // Status update persists
        RepairDto updated = repairService.updateStatus(principal, created.id(), new UpdateRepairStatusRequest("Ready"));
        assertEquals("Ready", updated.status());
        assertEquals("Ready", repairRepository.findById(created.id()).orElseThrow().getStatus());

        // Invalid status rejected
        BusinessException badStatus = assertThrows(BusinessException.class, () ->
            repairService.updateStatus(principal, created.id(), new UpdateRepairStatusRequest("Unknown"))
        );
        assertEquals("INVALID_STATUS", badStatus.getCode());
    }
}
