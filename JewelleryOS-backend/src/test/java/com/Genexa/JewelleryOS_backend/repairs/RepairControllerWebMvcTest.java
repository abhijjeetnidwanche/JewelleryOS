package com.Genexa.JewelleryOS_backend.repairs;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.Genexa.JewelleryOS_backend.common.GlobalExceptionHandler;
import com.Genexa.JewelleryOS_backend.repairs.RepairDtos.RepairDto;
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

class RepairControllerWebMvcTest {

    private MockMvc mockMvc;
    private RepairService repairService;

    @BeforeEach
    void setUp() {
        SecurityContextHolder.getContext().setAuthentication(
            new UsernamePasswordAuthenticationToken(
                new TenantPrincipal(1L, "admin", "Showroom Admin", 1L, 1L, "ADMIN"),
                null,
                List.of(new SimpleGrantedAuthority("ROLE_ADMIN"))
            )
        );
        repairService = mock(RepairService.class);
        mockMvc = MockMvcBuilders
            .standaloneSetup(new RepairController(repairService))
            .setControllerAdvice(new GlobalExceptionHandler())
            .build();
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void listsGetsCreatesAndUpdatesRepairsWithValidation() throws Exception {
        RepairDto dto = new RepairDto(
            1L, "REP-0001", 2L, "Aarav Sharma", "Gold Chain", "Clasp soldering",
            new BigDecimal("1250.00"), LocalDate.of(2026, 12, 28), "Received",
            Instant.now(), Instant.now()
        );
        when(repairService.listRepairs(any())).thenReturn(List.of(dto));
        when(repairService.getById(any(), eq(1L))).thenReturn(dto);
        when(repairService.createRepair(any(), any(), eq("rep-key-1"))).thenReturn(dto);
        when(repairService.updateStatus(any(), eq(1L), any())).thenReturn(
            new RepairDto(
                1L, "REP-0001", 2L, "Aarav Sharma", "Gold Chain", "Clasp soldering",
                new BigDecimal("1250.00"), LocalDate.of(2026, 12, 28), "Ready",
                Instant.now(), Instant.now()
            )
        );

        mockMvc.perform(get("/api/repairs"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$[0].repairNumber").value("REP-0001"))
            .andExpect(jsonPath("$[0].estimatedAmount").value(1250.00));

        mockMvc.perform(get("/api/repairs/1"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.itemName").value("Gold Chain"));

        mockMvc.perform(post("/api/repairs")
                .header("Idempotency-Key", "rep-key-1")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"customerId\":2,\"customerName\":\"Aarav Sharma\",\"itemName\":\"Gold Chain\",\"issueInstructions\":\"Clasp soldering\",\"estimatedAmount\":1250.00,\"promisedDate\":\"2026-12-28\"}"))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.repairNumber").value("REP-0001"));

        verify(repairService).createRepair(any(), any(), eq("rep-key-1"));

        mockMvc.perform(patch("/api/repairs/1/status")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"status\":\"Ready\"}"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.status").value("Ready"));

        // Blank item rejected
        mockMvc.perform(post("/api/repairs")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"customerName\":\"Aarav Sharma\",\"itemName\":\"   \",\"estimatedAmount\":500}"))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));

        // Negative estimate rejected
        mockMvc.perform(post("/api/repairs")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"customerName\":\"Aarav Sharma\",\"itemName\":\"Ring\",\"estimatedAmount\":-10}"))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));
    }
}
