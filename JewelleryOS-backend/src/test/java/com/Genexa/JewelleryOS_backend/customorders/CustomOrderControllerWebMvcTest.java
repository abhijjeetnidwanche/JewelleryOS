package com.Genexa.JewelleryOS_backend.customorders;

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
import com.Genexa.JewelleryOS_backend.customorders.CustomOrderDtos.CustomOrderDto;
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

class CustomOrderControllerWebMvcTest {

    private MockMvc mockMvc;
    private CustomOrderService orderService;

    @BeforeEach
    void setUp() {
        SecurityContextHolder.getContext().setAuthentication(
            new UsernamePasswordAuthenticationToken(
                new TenantPrincipal(1L, "admin", "Showroom Admin", 1L, 1L, "ADMIN"),
                null,
                List.of(new SimpleGrantedAuthority("ROLE_ADMIN"))
            )
        );
        orderService = mock(CustomOrderService.class);
        mockMvc = MockMvcBuilders
            .standaloneSetup(new CustomOrderController(orderService))
            .setControllerAdvice(new GlobalExceptionHandler())
            .build();
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void listsCreatesEditsUpdatesStatusAndValidatesCustomOrders() throws Exception {
        CustomOrderDto dto = new CustomOrderDto(
            1L, "CO-0001", 2L, "Aarav Sharma", "22K Bridal Haram",
            new BigDecimal("150000.00"), new BigDecimal("50000.00"), new BigDecimal("100000.00"),
            LocalDate.of(2026, 12, 30), "Advance taken", OrderSource.OFFLINE, null,
            Instant.now(), Instant.now()
        );
        when(orderService.listOrders(any())).thenReturn(List.of(dto));
        when(orderService.createOrder(any(), any(), eq("ord-key-1"))).thenReturn(dto);
        when(orderService.updateOrder(any(), eq(1L), any())).thenReturn(
            new CustomOrderDto(
                1L, "CO-0001", 2L, "Aarav Sharma", "22K Bridal Haram",
                new BigDecimal("160000.00"), new BigDecimal("70000.00"), new BigDecimal("90000.00"),
                LocalDate.of(2026, 12, 30), "In production", OrderSource.OFFLINE, null,
                Instant.now(), Instant.now()
            )
        );
        when(orderService.updateStatus(any(), eq(1L), any())).thenReturn(
            new CustomOrderDto(
                1L, "CO-0001", 2L, "Aarav Sharma", "22K Bridal Haram",
                new BigDecimal("160000.00"), new BigDecimal("70000.00"), new BigDecimal("90000.00"),
                LocalDate.of(2026, 12, 30), "Ready", OrderSource.OFFLINE, null,
                Instant.now(), Instant.now()
            )
        );

        mockMvc.perform(get("/api/orders"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$[0].orderNumber").value("CO-0001"))
            .andExpect(jsonPath("$[0].balanceAmount").value(100000.00))
            .andExpect(jsonPath("$[0].orderSource").value("OFFLINE"));

        mockMvc.perform(post("/api/orders")
                .header("Idempotency-Key", "ord-key-1")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"customerId\":2,\"customerName\":\"Aarav Sharma\",\"designAndMetal\":\"22K Bridal Haram\",\"quotedPrice\":150000,\"advanceReceived\":50000,\"promisedDate\":\"2026-12-30\"}"))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.orderNumber").value("CO-0001"))
            .andExpect(jsonPath("$.balanceAmount").value(100000.00));

        verify(orderService).createOrder(any(), any(), eq("ord-key-1"));

        mockMvc.perform(put("/api/orders/1")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"customerId\":2,\"customerName\":\"Aarav Sharma\",\"designAndMetal\":\"22K Bridal Haram\",\"quotedPrice\":160000,\"advanceReceived\":70000,\"promisedDate\":\"2026-12-30\",\"status\":\"In production\"}"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.balanceAmount").value(90000.00))
            .andExpect(jsonPath("$.status").value("In production"));

        mockMvc.perform(patch("/api/orders/1/status")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"status\":\"Ready\"}"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.status").value("Ready"));

        mockMvc.perform(post("/api/orders")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"customerName\":\"Aarav Sharma\",\"designAndMetal\":\"\",\"quotedPrice\":-10}"))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));
    }
}
