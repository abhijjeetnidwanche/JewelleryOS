package com.Genexa.JewelleryOS_backend.reports;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

public final class ReportDtos {
    private ReportDtos() {}

    public record DayCloseMethodDto(
        String methodCode,
        String methodLabel,
        BigDecimal receivedAmount
    ) {}

    public record DailySalesDto(
        LocalDate date,
        long invoiceCount,
        BigDecimal totalAmount
    ) {}

    public record StockByPurityDto(
        String metalType,
        String purityCode,
        String label,
        int pieces,
        BigDecimal netWeight,
        BigDecimal fineWeight,
        BigDecimal valueAtCost
    ) {}

    public record TopCustomerDto(
        Long customerId,
        String customerName,
        BigDecimal totalBought,
        BigDecimal balanceDue
    ) {}

    public record SupplierBalanceDto(
        Long supplierId,
        String supplierName,
        BigDecimal balanceDue
    ) {}

    public record ModuleSummaryDto(
        long repairsCount,
        long customOrdersCount,
        long karigarJobsCount,
        long goldSchemesCount,
        long purchasesCount
    ) {}

    public record ReportsOverviewDto(
        LocalDate reportDate,
        List<DayCloseMethodDto> dayClose,
        List<DailySalesDto> salesLast7Days,
        List<StockByPurityDto> stockByPurity,
        List<TopCustomerDto> topCustomers,
        List<SupplierBalanceDto> supplierBalances,
        ModuleSummaryDto moduleSummary
    ) {}
}
