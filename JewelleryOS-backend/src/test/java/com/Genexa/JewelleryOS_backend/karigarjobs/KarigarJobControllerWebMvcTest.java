package com.Genexa.JewelleryOS_backend.karigarjobs;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.Genexa.JewelleryOS_backend.common.GlobalExceptionHandler;
import com.Genexa.JewelleryOS_backend.karigarjobs.KarigarJobDtos.KarigarJobDto;
import com.Genexa.JewelleryOS_backend.security.TenantPrincipal;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

class KarigarJobControllerWebMvcTest {

    private MockMvc mockMvc;
    private KarigarJobService jobService;

    @BeforeEach
    void setUp() {
        SecurityContextHolder.getContext().setAuthentication(
            new UsernamePasswordAuthenticationToken(
                new TenantPrincipal(1L, "admin", "Showroom Admin", 1L, 1L, "ADMIN"),
                null,
                List.of(new SimpleGrantedAuthority("ROLE_ADMIN"))
            )
        );
        jobService = mock(KarigarJobService.class);
        mockMvc = MockMvcBuilders
            .standaloneSetup(new KarigarJobController(jobService))
            .setControllerAdvice(new GlobalExceptionHandler())
            .build();
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void listsCreatesGetsEditsUpdatesReceivedCompletesAndValidatesKarigarJobs() throws Exception {
        KarigarJobDto createdDto = new KarigarJobDto(
            1L, "KAR-0001", "Ramesh Soni", "22K Kundan Choker",
            new BigDecimal("25.500"), new BigDecimal("5.250"), new BigDecimal("20.250"),
            LocalDate.of(2026, 12, 30), "Received", Instant.now(), Instant.now()
        );
        when(jobService.listJobs(any())).thenReturn(List.of(createdDto));
        when(jobService.getById(any(), eq(1L))).thenReturn(createdDto);
        when(jobService.createJob(any(), any(), eq("kar-key-1"))).thenReturn(createdDto);
        when(jobService.updateJob(any(), eq(1L), any())).thenReturn(
            new KarigarJobDto(
                1L, "KAR-0001", "Ramesh Soni", "22K Bridal Choker",
                new BigDecimal("30.000"), new BigDecimal("18.500"), new BigDecimal("11.500"),
                LocalDate.of(2026, 12, 31), "In work", Instant.now(), Instant.now()
            )
        );
        when(jobService.updateReceivedMetal(any(), eq(1L), any())).thenReturn(
            new KarigarJobDto(
                1L, "KAR-0001", "Ramesh Soni", "22K Bridal Choker",
                new BigDecimal("30.000"), new BigDecimal("28.750"), new BigDecimal("1.250"),
                LocalDate.of(2026, 12, 31), "Received", Instant.now(), Instant.now()
            )
        );
        when(jobService.updateStatus(any(), eq(1L), any())).thenReturn(
            new KarigarJobDto(
                1L, "KAR-0001", "Ramesh Soni", "22K Bridal Choker",
                new BigDecimal("30.000"), new BigDecimal("28.750"), new BigDecimal("1.250"),
                LocalDate.of(2026, 12, 31), "In work", Instant.now(), Instant.now()
            )
        );
        when(jobService.markCompleted(any(), eq(1L))).thenReturn(
            new KarigarJobDto(
                1L, "KAR-0001", "Ramesh Soni", "22K Bridal Choker",
                new BigDecimal("30.000"), new BigDecimal("28.750"), new BigDecimal("1.250"),
                LocalDate.of(2026, 12, 31), "Completed", Instant.now(), Instant.now()
            )
        );

        mockMvc.perform(get("/api/karigar/jobs"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$[0].jobNumber").value("KAR-0001"))
            .andExpect(jsonPath("$[0].remainingMetal").value(20.250));

        mockMvc.perform(get("/api/karigar/jobs/1"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.karigarName").value("Ramesh Soni"));

        mockMvc.perform(post("/api/karigar/jobs")
                .header("Idempotency-Key", "kar-key-1")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"karigarName\":\"Ramesh Soni\",\"design\":\"22K Kundan Choker\",\"metalIssued\":25.5,\"metalReceived\":5.25,\"dueDate\":\"2026-12-30\"}"))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.jobNumber").value("KAR-0001"))
            .andExpect(jsonPath("$.remainingMetal").value(20.250));

        verify(jobService).createJob(any(), any(), eq("kar-key-1"));

        mockMvc.perform(put("/api/karigar/jobs/1")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"karigarName\":\"Ramesh Soni\",\"design\":\"22K Bridal Choker\",\"metalIssued\":30.000,\"metalReceived\":18.500,\"dueDate\":\"2026-12-31\",\"status\":\"In work\"}"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.remainingMetal").value(11.500))
            .andExpect(jsonPath("$.status").value("In work"));

        mockMvc.perform(patch("/api/karigar/jobs/1/received")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"metalReceived\":28.750}"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.metalReceived").value(28.750))
            .andExpect(jsonPath("$.remainingMetal").value(1.250));

        mockMvc.perform(patch("/api/karigar/jobs/1/status")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"status\":\"In work\"}"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.status").value("In work"));

        mockMvc.perform(patch("/api/karigar/jobs/1/complete"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.status").value("Completed"));

        mockMvc.perform(post("/api/karigar/jobs")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"karigarName\":\"\",\"design\":\"\",\"metalIssued\":-5}"))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));
    }
}
