package com.Genexa.JewelleryOS_backend.reports;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.Genexa.JewelleryOS_backend.common.GlobalExceptionHandler;
import com.Genexa.JewelleryOS_backend.reports.ReportDtos.*;
import com.Genexa.JewelleryOS_backend.security.TenantPrincipal;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

class ReportControllerWebMvcTest {

    private MockMvc mockMvc;
    private ReportService reportService;

    @BeforeEach
    void setUp() {
        SecurityContextHolder.getContext().setAuthentication(
            new UsernamePasswordAuthenticationToken(
                new TenantPrincipal(1L, "admin", "Showroom Admin", 1L, 1L, "ADMIN"),
                null,
                List.of(new SimpleGrantedAuthority("ROLE_ADMIN"))
            )
        );
        reportService = mock(ReportService.class);
        mockMvc = MockMvcBuilders
            .standaloneSetup(new ReportController(reportService))
            .setControllerAdvice(new GlobalExceptionHandler())
            .build();
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void returnsOverviewAndIndividualReportEndpoints() throws Exception {
        List<DayCloseMethodDto> dayClose = List.of(
            new DayCloseMethodDto("CASH", "Cash", new BigDecimal("25000.00")),
            new DayCloseMethodDto("UPI", "UPI", new BigDecimal("50000.00"))
        );
        List<DailySalesDto> sales7 = List.of(
            new DailySalesDto(LocalDate.of(2026, 12, 22), 2, new BigDecimal("75000.00"))
        );
        List<StockByPurityDto> stock = List.of(
            new StockByPurityDto("GOLD", "22K", "22K", 4, new BigDecimal("38.500"), new BigDecimal("35.266"), new BigDecimal("250000.00"))
        );
        List<TopCustomerDto> customers = List.of(
            new TopCustomerDto(2L, "Aarav Sharma", new BigDecimal("95000.00"), new BigDecimal("15000.00"))
        );
        List<SupplierBalanceDto> suppliers = List.of(
            new SupplierBalanceDto(8L, "Patel Gold Assay", new BigDecimal("42000.00"))
        );
        ReportsOverviewDto overview = new ReportsOverviewDto(
            LocalDate.of(2026, 12, 22),
            dayClose,
            sales7,
            stock,
            customers,
            suppliers,
            new ModuleSummaryDto(1, 2, 1, 2, 3)
        );

        when(reportService.getOverview(any())).thenReturn(overview);
        when(reportService.getDayClose(any())).thenReturn(dayClose);
        when(reportService.getSalesLast7Days(any())).thenReturn(sales7);
        when(reportService.getStockByPurity(any())).thenReturn(stock);
        when(reportService.getTopCustomers(any())).thenReturn(customers);
        when(reportService.getSupplierBalances(any())).thenReturn(suppliers);

        mockMvc.perform(get("/api/reports"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.dayClose[0].methodLabel").value("Cash"))
            .andExpect(jsonPath("$.dayClose[0].receivedAmount").value(25000.00))
            .andExpect(jsonPath("$.salesLast7Days[0].invoiceCount").value(2))
            .andExpect(jsonPath("$.stockByPurity[0].purityCode").value("22K"))
            .andExpect(jsonPath("$.topCustomers[0].customerName").value("Aarav Sharma"))
            .andExpect(jsonPath("$.supplierBalances[0].supplierName").value("Patel Gold Assay"));

        mockMvc.perform(get("/api/reports/day-close"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$[1].methodCode").value("UPI"));

        mockMvc.perform(get("/api/reports/sales"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$[0].totalAmount").value(75000.00));

        mockMvc.perform(get("/api/reports/stock"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$[0].pieces").value(4));

        mockMvc.perform(get("/api/reports/top-customers"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$[0].balanceDue").value(15000.00));

        mockMvc.perform(get("/api/reports/suppliers"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$[0].balanceDue").value(42000.00));
    }
}
