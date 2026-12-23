package com.Genexa.JewelleryOS_backend.reports;

import com.Genexa.JewelleryOS_backend.customers.Customer;
import com.Genexa.JewelleryOS_backend.customers.CustomerRepository;
import com.Genexa.JewelleryOS_backend.customorders.CustomOrderRepository;
import com.Genexa.JewelleryOS_backend.goldrates.GoldRate;
import com.Genexa.JewelleryOS_backend.goldrates.GoldRateRepository;
import com.Genexa.JewelleryOS_backend.goldschemes.GoldSchemeRepository;
import com.Genexa.JewelleryOS_backend.invoices.InvoiceRepository;
import com.Genexa.JewelleryOS_backend.karigarjobs.KarigarJobRepository;
import com.Genexa.JewelleryOS_backend.payments.PaymentMethod;
import com.Genexa.JewelleryOS_backend.payments.PaymentRepository;
import com.Genexa.JewelleryOS_backend.products.Product;
import com.Genexa.JewelleryOS_backend.products.ProductRepository;
import com.Genexa.JewelleryOS_backend.purchases.PurchaseRepository;
import com.Genexa.JewelleryOS_backend.repairs.RepairRepository;
import com.Genexa.JewelleryOS_backend.reports.ReportDtos.*;
import com.Genexa.JewelleryOS_backend.security.TenantPrincipal;
import com.Genexa.JewelleryOS_backend.suppliers.SupplierRepository;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ReportService {

    private static final BigDecimal ZERO_MONEY = BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
    private static final BigDecimal ZERO_WEIGHT = BigDecimal.ZERO.setScale(3, RoundingMode.HALF_UP);
    private static final BigDecimal ONE_THOUSAND = new BigDecimal("1000");
    private static final int TOP_CUSTOMERS_LIMIT = 5;
    private static final int SALES_WINDOW_DAYS = 7;

    private static final Map<String, Integer> FALLBACK_TOUCH = Map.ofEntries(
        Map.entry("24K", 999),
        Map.entry("22K", 916),
        Map.entry("20K", 833),
        Map.entry("18K", 750),
        Map.entry("14K", 585),
        Map.entry("SIL925", 925),
        Map.entry("SIL999", 999),
        Map.entry("PT950", 950)
    );

    private static final List<String> PURITY_DISPLAY_ORDER = List.of("24K", "22K", "20K", "18K", "14K", "SIL925", "SIL999", "PT950");

    private final PaymentRepository paymentRepository;
    private final InvoiceRepository invoiceRepository;
    private final ProductRepository productRepository;
    private final GoldRateRepository goldRateRepository;
    private final CustomerRepository customerRepository;
    private final SupplierRepository supplierRepository;
    private final PurchaseRepository purchaseRepository;
    private final RepairRepository repairRepository;
    private final CustomOrderRepository customOrderRepository;
    private final KarigarJobRepository karigarJobRepository;
    private final GoldSchemeRepository goldSchemeRepository;

    public ReportService(
        PaymentRepository paymentRepository,
        InvoiceRepository invoiceRepository,
        ProductRepository productRepository,
        GoldRateRepository goldRateRepository,
        CustomerRepository customerRepository,
        SupplierRepository supplierRepository,
        PurchaseRepository purchaseRepository,
        RepairRepository repairRepository,
        CustomOrderRepository customOrderRepository,
        KarigarJobRepository karigarJobRepository,
        GoldSchemeRepository goldSchemeRepository
    ) {
        this.paymentRepository = paymentRepository;
        this.invoiceRepository = invoiceRepository;
        this.productRepository = productRepository;
        this.goldRateRepository = goldRateRepository;
        this.customerRepository = customerRepository;
        this.supplierRepository = supplierRepository;
        this.purchaseRepository = purchaseRepository;
        this.repairRepository = repairRepository;
        this.customOrderRepository = customOrderRepository;
        this.karigarJobRepository = karigarJobRepository;
        this.goldSchemeRepository = goldSchemeRepository;
    }

    @Transactional(readOnly = true)
    public ReportsOverviewDto getOverview(TenantPrincipal principal) {
        ZoneId zone = ZoneId.systemDefault();
        LocalDate today = LocalDate.now(zone);

        return new ReportsOverviewDto(
            today,
            getDayClose(principal, today, zone),
            getSalesLast7Days(principal, today, zone),
            getStockByPurity(principal),
            getTopCustomers(principal),
            getSupplierBalances(principal),
            getModuleSummary(principal)
        );
    }

    @Transactional(readOnly = true)
    public List<DayCloseMethodDto> getDayClose(TenantPrincipal principal) {
        ZoneId zone = ZoneId.systemDefault();
        return getDayClose(principal, LocalDate.now(zone), zone);
    }

    @Transactional(readOnly = true)
    public List<DailySalesDto> getSalesLast7Days(TenantPrincipal principal) {
        ZoneId zone = ZoneId.systemDefault();
        return getSalesLast7Days(principal, LocalDate.now(zone), zone);
    }

    @Transactional(readOnly = true)
    public List<StockByPurityDto> getStockByPurity(TenantPrincipal principal) {
        List<Product> products = productRepository.findByOrganizationIdAndBranchIdAndActiveTrueOrderBySkuAsc(
            principal.organizationId(),
            principal.branchId()
        );

        Map<String, Integer> touchByPurity = new HashMap<>(FALLBACK_TOUCH);
        for (GoldRate rate : goldRateRepository.findByOrganizationIdAndCurrentTrueOrderByTouchPerMilleDesc(principal.organizationId())) {
            if (rate.getPurityCode() != null && rate.getTouchPerMille() != null) {
                touchByPurity.put(rate.getPurityCode().trim().toUpperCase(Locale.ROOT), rate.getTouchPerMille());
            }
        }

        Map<String, StockAccumulator> grouped = new LinkedHashMap<>();
        for (Product product : products) {
            int qty = product.getAvailableQty() == null ? 0 : product.getAvailableQty();
            if (qty <= 0) {
                continue;
            }
            String purity = normalizeCode(product.getPurityCode(), "OTHER");
            String metal = normalizeCode(product.getMetalType(), "GOLD");
            String key = metal + "::" + purity;

            int touch = touchByPurity.getOrDefault(purity, 1000);
            BigDecimal qtyBd = BigDecimal.valueOf(qty);
            BigDecimal netWtPerPiece = nonNegative(product.getNetWeight()).setScale(3, RoundingMode.HALF_UP);
            BigDecimal totalNetWt = netWtPerPiece.multiply(qtyBd).setScale(3, RoundingMode.HALF_UP);
            BigDecimal totalFineWt = totalNetWt
                .multiply(BigDecimal.valueOf(touch))
                .divide(ONE_THOUSAND, 3, RoundingMode.HALF_UP);
            BigDecimal costPerPiece = nonNegative(product.getCostPrice()).setScale(2, RoundingMode.HALF_UP);
            BigDecimal totalCostVal = costPerPiece.multiply(qtyBd).setScale(2, RoundingMode.HALF_UP);

            StockAccumulator acc = grouped.computeIfAbsent(key, ignored -> new StockAccumulator(metal, purity));
            acc.pieces += qty;
            acc.netWeight = acc.netWeight.add(totalNetWt).setScale(3, RoundingMode.HALF_UP);
            acc.fineWeight = acc.fineWeight.add(totalFineWt).setScale(3, RoundingMode.HALF_UP);
            acc.valueAtCost = acc.valueAtCost.add(totalCostVal).setScale(2, RoundingMode.HALF_UP);
        }

        return grouped.values().stream()
            .sorted(Comparator
                .comparingInt((StockAccumulator a) -> {
                    int idx = PURITY_DISPLAY_ORDER.indexOf(a.purityCode);
                    return idx >= 0 ? idx : Integer.MAX_VALUE;
                })
                .thenComparing(a -> a.purityCode)
                .thenComparing(a -> a.metalType))
            .map(a -> new StockByPurityDto(
                a.metalType,
                a.purityCode,
                formatPurityLabel(a.metalType, a.purityCode),
                a.pieces,
                a.netWeight,
                a.fineWeight,
                a.valueAtCost
            ))
            .toList();
    }

    @Transactional(readOnly = true)
    public List<TopCustomerDto> getTopCustomers(TenantPrincipal principal) {
        List<Customer> namedCustomers = customerRepository
            .findByOrganizationIdAndActiveTrueAndWalkInFalseOrderByCreatedAtDescIdDesc(principal.organizationId());
        if (namedCustomers.isEmpty()) {
            return List.of();
        }

        Map<Long, BigDecimal[]> invoiceStatsByCustomer = new HashMap<>();
        for (Object[] row : invoiceRepository.sumCustomerTotalsAndBalances(principal.organizationId(), principal.branchId())) {
            Long customerId = (Long) row[0];
            BigDecimal totalBought = toMoney(row[1]);
            BigDecimal balanceDue = toMoney(row[2]);
            invoiceStatsByCustomer.put(customerId, new BigDecimal[]{ totalBought, balanceDue });
        }

        return namedCustomers.stream()
            .map(c -> {
                BigDecimal[] stats = invoiceStatsByCustomer.get(c.getId());
                BigDecimal totalBought = stats != null ? stats[0] : toMoney(c.getTotalSpent());
                BigDecimal balanceDue = stats != null ? stats[1] : toMoney(c.getBalance());
                return new TopCustomerDto(c.getId(), c.getName(), totalBought, balanceDue);
            })
            .sorted(Comparator
                .comparing(TopCustomerDto::totalBought, Comparator.reverseOrder())
                .thenComparing(TopCustomerDto::balanceDue, Comparator.reverseOrder())
                .thenComparing(TopCustomerDto::customerId))
            .limit(TOP_CUSTOMERS_LIMIT)
            .toList();
    }

    @Transactional(readOnly = true)
    public List<SupplierBalanceDto> getSupplierBalances(TenantPrincipal principal) {
        return supplierRepository
            .findByOrganizationIdAndActiveTrueOrderByBalanceDueDescNameAsc(principal.organizationId())
            .stream()
            .map(s -> new SupplierBalanceDto(s.getId(), s.getName(), toMoney(s.getBalanceDue())))
            .toList();
    }

    private List<DayCloseMethodDto> getDayClose(TenantPrincipal principal, LocalDate today, ZoneId zone) {
        Instant startOfDay = today.atStartOfDay(zone).toInstant();
        Instant endOfDay = today.plusDays(1).atStartOfDay(zone).toInstant();

        Map<PaymentMethod, BigDecimal> totalsByMethod = new EnumMap<>(PaymentMethod.class);
        for (PaymentMethod method : PaymentMethod.values()) {
            totalsByMethod.put(method, ZERO_MONEY);
        }

        for (Object[] row : paymentRepository.sumPaymentsByMethodBetween(
            principal.organizationId(),
            principal.branchId(),
            startOfDay,
            endOfDay
        )) {
            String rawMethod = row[0] == null ? "OTHER" : row[0].toString();
            PaymentMethod method;
            try {
                method = PaymentMethod.fromString(rawMethod);
            } catch (Exception ex) {
                method = PaymentMethod.OTHER;
            }
            BigDecimal sum = toMoney(row[1]);
            totalsByMethod.merge(method, sum, (a, b) -> a.add(b).setScale(2, RoundingMode.HALF_UP));
        }

        List<DayCloseMethodDto> rows = new ArrayList<>();
        for (PaymentMethod method : PaymentMethod.values()) {
            rows.add(new DayCloseMethodDto(method.name(), formatMethodLabel(method), totalsByMethod.get(method)));
        }
        return rows;
    }

    private List<DailySalesDto> getSalesLast7Days(TenantPrincipal principal, LocalDate today, ZoneId zone) {
        LocalDate startDay = today.minusDays(SALES_WINDOW_DAYS - 1L);
        Instant startInstant = startDay.atStartOfDay(zone).toInstant();
        Instant endInstant = today.plusDays(1).atStartOfDay(zone).toInstant();

        Map<LocalDate, DailyAccumulator> byDate = new LinkedHashMap<>();
        for (int i = 0; i < SALES_WINDOW_DAYS; i++) {
            LocalDate day = today.minusDays(i);
            byDate.put(day, new DailyAccumulator());
        }

        for (Object[] row : invoiceRepository.findInvoiceAmountsInWindow(
            principal.organizationId(),
            principal.branchId(),
            startInstant,
            endInstant
        )) {
            Instant issuedAt = (Instant) row[0];
            BigDecimal invoiceTotal = toMoney(row[1]);
            LocalDate day = issuedAt.atZone(zone).toLocalDate();
            DailyAccumulator acc = byDate.get(day);
            if (acc != null) {
                acc.invoiceCount += 1;
                acc.totalAmount = acc.totalAmount.add(invoiceTotal).setScale(2, RoundingMode.HALF_UP);
            }
        }

        return byDate.entrySet().stream()
            .map(e -> new DailySalesDto(e.getKey(), e.getValue().invoiceCount, e.getValue().totalAmount))
            .toList();
    }

    private ModuleSummaryDto getModuleSummary(TenantPrincipal principal) {
        long orgId = principal.organizationId();
        long branchId = principal.branchId();
        return new ModuleSummaryDto(
            repairRepository.findByOrganizationIdAndBranchIdOrderByCreatedAtDescIdDesc(orgId, branchId).size(),
            customOrderRepository.findByOrganizationIdAndBranchIdOrderByCreatedAtDescIdDesc(orgId, branchId).size(),
            karigarJobRepository.findByOrganizationIdAndBranchIdOrderByCreatedAtDescIdDesc(orgId, branchId).size(),
            goldSchemeRepository.findByOrganizationIdAndBranchIdOrderByCreatedAtDescIdDesc(orgId, branchId).size(),
            purchaseRepository.findHistoryByOrganizationAndBranch(orgId, branchId).size()
        );
    }

    private static String formatMethodLabel(PaymentMethod method) {
        return switch (method) {
            case CASH -> "Cash";
            case UPI -> "UPI";
            case CARD -> "Card";
            case BANK_TRANSFER -> "Bank transfer";
            case OTHER -> "Other";
        };
    }

    private static String formatPurityLabel(String metalType, String purityCode) {
        if ("SIL925".equalsIgnoreCase(purityCode) || "SIL999".equalsIgnoreCase(purityCode)) {
            return purityCode;
        }
        if ("GOLD".equalsIgnoreCase(metalType)) {
            return purityCode;
        }
        return purityCode + " (" + metalType + ")";
    }

    private static String normalizeCode(String raw, String fallback) {
        if (raw == null || raw.isBlank()) {
            return fallback;
        }
        return raw.trim().toUpperCase(Locale.ROOT);
    }

    private static BigDecimal nonNegative(BigDecimal val) {
        if (val == null || val.compareTo(BigDecimal.ZERO) < 0) {
            return BigDecimal.ZERO;
        }
        return val;
    }

    private static BigDecimal toMoney(Object val) {
        if (val == null) {
            return ZERO_MONEY;
        }
        if (val instanceof BigDecimal bd) {
            return bd.setScale(2, RoundingMode.HALF_UP);
        }
        if (val instanceof Number n) {
            return BigDecimal.valueOf(n.doubleValue()).setScale(2, RoundingMode.HALF_UP);
        }
        return new BigDecimal(val.toString()).setScale(2, RoundingMode.HALF_UP);
    }

    private static final class DailyAccumulator {
        long invoiceCount = 0;
        BigDecimal totalAmount = ZERO_MONEY;
    }

    private static final class StockAccumulator {
        final String metalType;
        final String purityCode;
        int pieces = 0;
        BigDecimal netWeight = ZERO_WEIGHT;
        BigDecimal fineWeight = ZERO_WEIGHT;
        BigDecimal valueAtCost = ZERO_MONEY;

        StockAccumulator(String metalType, String purityCode) {
            this.metalType = metalType;
            this.purityCode = purityCode;
        }
    }
}
