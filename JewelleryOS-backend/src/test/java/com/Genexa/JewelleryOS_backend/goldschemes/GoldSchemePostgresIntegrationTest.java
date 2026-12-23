package com.Genexa.JewelleryOS_backend.goldschemes;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.Genexa.JewelleryOS_backend.common.BusinessException;
import com.Genexa.JewelleryOS_backend.customers.CustomerRepository;
import com.Genexa.JewelleryOS_backend.goldschemes.GoldSchemeDtos.CreateGoldSchemeRequest;
import com.Genexa.JewelleryOS_backend.goldschemes.GoldSchemeDtos.GoldSchemeDto;
import com.Genexa.JewelleryOS_backend.goldschemes.GoldSchemeDtos.UpdateGoldSchemeRequest;
import com.Genexa.JewelleryOS_backend.goldschemes.GoldSchemeDtos.UpdateInstalmentsRequest;
import com.Genexa.JewelleryOS_backend.security.TenantPrincipal;
import java.math.BigDecimal;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.WebApplicationContext;

@SpringBootTest
@ActiveProfiles("local-dev")
@Transactional
class GoldSchemePostgresIntegrationTest {

    @Autowired private GoldSchemeService schemeService;
    @Autowired private GoldSchemeRepository schemeRepository;
    @Autowired private CustomerRepository customerRepository;
    @Autowired private WebApplicationContext context;

    private final TenantPrincipal principal = new TenantPrincipal(1L, "admin", "Showroom Admin", 1L, 1L, "ADMIN");

    @Test
    void createsEditsUpdatesInstalmentsAutoCompletesAndReusesExistingCustomer() throws Exception {
        MockMvc mockMvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
        mockMvc.perform(get("/api/schemes")
                .with(req -> {
                    req.setRemoteAddr("127.0.0.1");
                    return req;
                }))
            .andExpect(status().isOk());

        long customerCountBefore = customerRepository.count();
        String key = "sch-int-" + System.nanoTime();

        CreateGoldSchemeRequest req = new CreateGoldSchemeRequest(
            null,
            "Priya Patel — 9819223344",
            "Swarna Samriddhi 12M",
            new BigDecimal("5000.00"),
            2,
            12,
            null
        );

        GoldSchemeDto created = schemeService.createScheme(principal, req, key);
        assertNotNull(created.id());
        assertTrue(created.schemeNumber().startsWith("SCH-"));
        assertEquals(3L, created.customerId());
        assertEquals("Priya Patel", created.customerName());
        assertEquals(new BigDecimal("5000.00"), created.monthlyInstalment());
        assertEquals(2, created.instalmentsPaid());
        assertEquals(12, created.totalInstalments());
        assertEquals(10, created.remainingInstalments());
        assertEquals(new BigDecimal("60000.00"), created.totalSchemeAmount());
        assertEquals(new BigDecimal("10000.00"), created.totalPaidAmount());
        assertEquals(new BigDecimal("50000.00"), created.remainingBalance());
        assertEquals("Active", created.status());

        // No duplicate customer created
        assertEquals(customerCountBefore, customerRepository.count());

        // Idempotent retry returns same scheme
        GoldSchemeDto retried = schemeService.createScheme(principal, req, key);
        assertEquals(created.id(), retried.id());

        // Edit scheme recalculates BigDecimal amounts
        GoldSchemeDto edited = schemeService.updateScheme(principal, created.id(), new UpdateGoldSchemeRequest(
            3L,
            "Priya Patel",
            "Swarna Samriddhi Plus",
            new BigDecimal("7500.50"),
            5,
            10
        ));
        assertEquals(5, edited.remainingInstalments());
        assertEquals(new BigDecimal("75005.00"), edited.totalSchemeAmount());
        assertEquals(new BigDecimal("37502.50"), edited.totalPaidAmount());
        assertEquals(new BigDecimal("37502.50"), edited.remainingBalance());
        assertEquals("Active", edited.status());

        // Updating instalments paid to total auto-marks Completed
        GoldSchemeDto completed = schemeService.updateInstalments(
            principal,
            created.id(),
            new UpdateInstalmentsRequest(10)
        );
        assertEquals(10, completed.instalmentsPaid());
        assertEquals(0, completed.remainingInstalments());
        assertEquals(new BigDecimal("75005.00"), completed.totalPaidAmount());
        assertEquals(new BigDecimal("0.00"), completed.remainingBalance());
        assertEquals("Completed", completed.status());

        // Reject instalmentsPaid > totalInstalments
        BusinessException exceedEx = assertThrows(BusinessException.class, () ->
            schemeService.updateInstalments(principal, created.id(), new UpdateInstalmentsRequest(11))
        );
        assertEquals("INVALID_INSTALMENTS_PAID", exceedEx.getCode());

        // Reject zero monthly instalment
        BusinessException zeroInstEx = assertThrows(BusinessException.class, () ->
            schemeService.createScheme(principal, new CreateGoldSchemeRequest(
                3L, "Priya Patel", "Zero Plan", BigDecimal.ZERO, 0, 6, null
            ), null)
        );
        assertEquals("INVALID_INSTALMENT", zeroInstEx.getCode());

        List<GoldSchemeDto> list = schemeService.listSchemes(principal);
        assertTrue(list.stream().anyMatch(s -> s.id().equals(created.id())));
        assertTrue(schemeRepository.findById(created.id()).isPresent());
    }
}
