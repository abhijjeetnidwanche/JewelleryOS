package com.Genexa.JewelleryOS_backend.goldschemes;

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
import com.Genexa.JewelleryOS_backend.goldschemes.GoldSchemeDtos.GoldSchemeDto;
import com.Genexa.JewelleryOS_backend.security.TenantPrincipal;
import java.math.BigDecimal;
import java.time.Instant;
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

class GoldSchemeControllerWebMvcTest {

    private MockMvc mockMvc;
    private GoldSchemeService schemeService;

    @BeforeEach
    void setUp() {
        SecurityContextHolder.getContext().setAuthentication(
            new UsernamePasswordAuthenticationToken(
                new TenantPrincipal(1L, "admin", "Showroom Admin", 1L, 1L, "ADMIN"),
                null,
                List.of(new SimpleGrantedAuthority("ROLE_ADMIN"))
            )
        );
        schemeService = mock(GoldSchemeService.class);
        mockMvc = MockMvcBuilders
            .standaloneSetup(new GoldSchemeController(schemeService))
            .setControllerAdvice(new GlobalExceptionHandler())
            .build();
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void listsCreatesGetsEditsUpdatesInstalmentsAndValidatesGoldSchemes() throws Exception {
        GoldSchemeDto createdDto = new GoldSchemeDto(
            1L, "SCH-0001", 2L, "Aarav Sharma", "Swarna Labh 11+1",
            new BigDecimal("5000.00"), 3, 12, 9,
            new BigDecimal("60000.00"), new BigDecimal("15000.00"), new BigDecimal("45000.00"),
            "Active", Instant.now(), Instant.now()
        );
        when(schemeService.listSchemes(any())).thenReturn(List.of(createdDto));
        when(schemeService.getById(any(), eq(1L))).thenReturn(createdDto);
        when(schemeService.createScheme(any(), any(), eq("sch-key-1"))).thenReturn(createdDto);
        when(schemeService.updateScheme(any(), eq(1L), any())).thenReturn(
            new GoldSchemeDto(
                1L, "SCH-0001", 2L, "Aarav Sharma", "Swarna Labh Gold",
                new BigDecimal("6000.00"), 6, 12, 6,
                new BigDecimal("72000.00"), new BigDecimal("36000.00"), new BigDecimal("36000.00"),
                "Active", Instant.now(), Instant.now()
            )
        );
        when(schemeService.updateInstalments(any(), eq(1L), any())).thenReturn(
            new GoldSchemeDto(
                1L, "SCH-0001", 2L, "Aarav Sharma", "Swarna Labh Gold",
                new BigDecimal("6000.00"), 12, 12, 0,
                new BigDecimal("72000.00"), new BigDecimal("72000.00"), new BigDecimal("0.00"),
                "Completed", Instant.now(), Instant.now()
            )
        );

        mockMvc.perform(get("/api/schemes"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$[0].schemeNumber").value("SCH-0001"))
            .andExpect(jsonPath("$[0].remainingInstalments").value(9))
            .andExpect(jsonPath("$[0].remainingBalance").value(45000.00));

        mockMvc.perform(get("/api/schemes/1"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.customerName").value("Aarav Sharma"));

        mockMvc.perform(post("/api/schemes")
                .header("Idempotency-Key", "sch-key-1")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"customerId\":2,\"customerName\":\"Aarav Sharma\",\"planName\":\"Swarna Labh 11+1\",\"monthlyInstalment\":5000,\"instalmentsPaid\":3,\"totalInstalments\":12}"))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.schemeNumber").value("SCH-0001"))
            .andExpect(jsonPath("$.totalSchemeAmount").value(60000.00));

        verify(schemeService).createScheme(any(), any(), eq("sch-key-1"));

        mockMvc.perform(put("/api/schemes/1")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"customerId\":2,\"customerName\":\"Aarav Sharma\",\"planName\":\"Swarna Labh Gold\",\"monthlyInstalment\":6000,\"instalmentsPaid\":6,\"totalInstalments\":12}"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.totalPaidAmount").value(36000.00))
            .andExpect(jsonPath("$.remainingBalance").value(36000.00));

        mockMvc.perform(patch("/api/schemes/1/instalments")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"instalmentsPaid\":12}"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.remainingInstalments").value(0))
            .andExpect(jsonPath("$.remainingBalance").value(0.00))
            .andExpect(jsonPath("$.status").value("Completed"));

        mockMvc.perform(post("/api/schemes")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"customerName\":\"\",\"planName\":\"\",\"monthlyInstalment\":0,\"instalmentsPaid\":-1,\"totalInstalments\":0}"))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));
    }
}
