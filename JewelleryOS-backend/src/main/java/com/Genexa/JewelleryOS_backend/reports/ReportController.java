package com.Genexa.JewelleryOS_backend.reports;

import com.Genexa.JewelleryOS_backend.reports.ReportDtos.*;
import com.Genexa.JewelleryOS_backend.security.AuthService;
import com.Genexa.JewelleryOS_backend.security.TenantPrincipal;
import java.util.List;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/reports")
public class ReportController {

    private final ReportService reportService;

    public ReportController(ReportService reportService) {
        this.reportService = reportService;
    }

    @GetMapping
    public ReportsOverviewDto getOverview() {
        TenantPrincipal principal = AuthService.requirePrincipal();
        return reportService.getOverview(principal);
    }

    @GetMapping("/day-close")
    public List<DayCloseMethodDto> getDayClose() {
        TenantPrincipal principal = AuthService.requirePrincipal();
        return reportService.getDayClose(principal);
    }

    @GetMapping("/sales")
    public List<DailySalesDto> getSalesLast7Days() {
        TenantPrincipal principal = AuthService.requirePrincipal();
        return reportService.getSalesLast7Days(principal);
    }

    @GetMapping("/stock")
    public List<StockByPurityDto> getStockByPurity() {
        TenantPrincipal principal = AuthService.requirePrincipal();
        return reportService.getStockByPurity(principal);
    }

    @GetMapping("/top-customers")
    public List<TopCustomerDto> getTopCustomers() {
        TenantPrincipal principal = AuthService.requirePrincipal();
        return reportService.getTopCustomers(principal);
    }

    @GetMapping("/suppliers")
    public List<SupplierBalanceDto> getSupplierBalances() {
        TenantPrincipal principal = AuthService.requirePrincipal();
        return reportService.getSupplierBalances(principal);
    }
}
