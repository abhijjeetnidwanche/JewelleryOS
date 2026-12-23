package com.Genexa.JewelleryOS_backend.karigarjobs;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.Genexa.JewelleryOS_backend.karigarjobs.KarigarJobDtos.CreateKarigarJobRequest;
import com.Genexa.JewelleryOS_backend.karigarjobs.KarigarJobDtos.KarigarJobDto;
import com.Genexa.JewelleryOS_backend.karigarjobs.KarigarJobDtos.UpdateKarigarJobRequest;
import com.Genexa.JewelleryOS_backend.karigarjobs.KarigarJobDtos.UpdateKarigarJobStatusRequest;
import com.Genexa.JewelleryOS_backend.karigarjobs.KarigarJobDtos.UpdateReceivedMetalRequest;
import com.Genexa.JewelleryOS_backend.security.TenantPrincipal;
import java.math.BigDecimal;
import java.time.LocalDate;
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
class KarigarJobPostgresIntegrationTest {

    @Autowired private KarigarJobService jobService;
    @Autowired private KarigarJobRepository jobRepository;
    @Autowired private WebApplicationContext context;

    private final TenantPrincipal principal = new TenantPrincipal(1L, "admin", "Showroom Admin", 1L, 1L, "ADMIN");

    @Test
    void createsEditsUpdatesReceivedCompletesComputesBigDecimalAndAllowsLocalDevAccess() throws Exception {
        MockMvc mockMvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
        mockMvc.perform(get("/api/karigar/jobs")
                .with(req -> {
                    req.setRemoteAddr("127.0.0.1");
                    return req;
                }))
            .andExpect(status().isOk());

        String key = "kar-int-" + System.nanoTime();
        CreateKarigarJobRequest req = new CreateKarigarJobRequest(
            "Mahesh Verma",
            "22K Temple Necklace",
            new BigDecimal("42.375"),
            new BigDecimal("10.125"),
            LocalDate.of(2026, 12, 31),
            null
        );

        KarigarJobDto created = jobService.createJob(principal, req, key);
        assertNotNull(created.id());
        assertTrue(created.jobNumber().startsWith("KAR-"));
        assertEquals("Mahesh Verma", created.karigarName());
        assertEquals("22K Temple Necklace", created.design());
        assertEquals(new BigDecimal("42.375"), created.metalIssued());
        assertEquals(new BigDecimal("10.125"), created.metalReceived());
        assertEquals(new BigDecimal("32.250"), created.remainingMetal());
        assertEquals("Received", created.status());

        KarigarJobDto retried = jobService.createJob(principal, req, key);
        assertEquals(created.id(), retried.id());

        KarigarJobDto edited = jobService.updateJob(principal, created.id(), new UpdateKarigarJobRequest(
            "Mahesh Verma",
            "22K Bridal Temple Necklace",
            new BigDecimal("45.000"),
            new BigDecimal("22.625"),
            LocalDate.of(2027, 1, 5),
            "In work"
        ));
        assertEquals(new BigDecimal("22.375"), edited.remainingMetal());
        assertEquals("In work", edited.status());

        KarigarJobDto updatedReceived = jobService.updateReceivedMetal(
            principal,
            created.id(),
            new UpdateReceivedMetalRequest(new BigDecimal("43.875"))
        );
        assertEquals(new BigDecimal("43.875"), updatedReceived.metalReceived());
        assertEquals(new BigDecimal("1.125"), updatedReceived.remainingMetal());

        KarigarJobDto statusUpdated = jobService.updateStatus(
            principal,
            created.id(),
            new UpdateKarigarJobStatusRequest("Received")
        );
        assertEquals("Received", statusUpdated.status());

        KarigarJobDto completed = jobService.markCompleted(principal, created.id());
        assertEquals("Completed", completed.status());

        KarigarJobDto fetched = jobService.getById(principal, created.id());
        assertEquals(created.id(), fetched.id());
        assertEquals(new BigDecimal("1.125"), fetched.remainingMetal());

        List<KarigarJobDto> list = jobService.listJobs(principal);
        assertTrue(list.stream().anyMatch(j -> j.id().equals(created.id())));
        assertTrue(jobRepository.findById(created.id()).isPresent());
    }
}
