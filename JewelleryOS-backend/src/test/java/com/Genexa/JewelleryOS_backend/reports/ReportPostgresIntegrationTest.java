package com.Genexa.JewelleryOS_backend.reports;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.Genexa.JewelleryOS_backend.customers.CustomerDtos.CreateCustomerRequest;
import com.Genexa.JewelleryOS_backend.customers.CustomerDtos.CustomerDto;
import com.Genexa.JewelleryOS_backend.customers.CustomerService;
import com.Genexa.JewelleryOS_backend.payments.PaymentDtos.CreatePaymentRequest;
import com.Genexa.JewelleryOS_backend.payments.PaymentService;
import com.Genexa.JewelleryOS_backend.products.Product;
import com.Genexa.JewelleryOS_backend.products.ProductRepository;
import com.Genexa.JewelleryOS_backend.purchases.PurchaseDtos.CreatePurchaseRequest;
import com.Genexa.JewelleryOS_backend.purchases.PurchaseService;
import com.Genexa.JewelleryOS_backend.reports.ReportDtos.*;
import com.Genexa.JewelleryOS_backend.sales.SaleDtos.CreateSaleRequest;
import com.Genexa.JewelleryOS_backend.sales.SaleDtos.PaymentEntryRequest;
import com.Genexa.JewelleryOS_backend.sales.SaleDtos.SaleLineRequest;
import com.Genexa.JewelleryOS_backend.sales.SaleDtos.SaleResponse;
import com.Genexa.JewelleryOS_backend.sales.SaleService;
import com.Genexa.JewelleryOS_backend.security.TenantPrincipal;
import com.Genexa.JewelleryOS_backend.suppliers.SupplierDtos.CreateSupplierRequest;
import com.Genexa.JewelleryOS_backend.suppliers.SupplierDtos.RecordSupplierPaymentRequest;
import com.Genexa.JewelleryOS_backend.suppliers.SupplierDtos.SupplierDto;
import com.Genexa.JewelleryOS_backend.suppliers.SupplierService;
import java.math.BigDecimal;
import java.math.RoundingMode;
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
class ReportPostgresIntegrationTest {

    @Autowired private ReportService reportService;
    @Autowired private CustomerService customerService;
    @Autowired private ProductRepository productRepository;
    @Autowired private SaleService saleService;
    @Autowired private PaymentService paymentService;
    @Autowired private SupplierService supplierService;
    @Autowired private PurchaseService purchaseService;
    @Autowired private WebApplicationContext context;

    private final TenantPrincipal principal = new TenantPrincipal(1L, "admin", "Showroom Admin", 1L, 1L, "ADMIN");

    @Test
    void computesReportsFromLivePostgresRecordsAndUpdatesAfterSalePaymentAndPurchase() throws Exception {
        MockMvc mockMvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
        for (String path : List.of(
            "/api/reports",
            "/api/reports/day-close",
            "/api/reports/sales",
            "/api/reports/stock",
            "/api/reports/top-customers",
            "/api/reports/suppliers"
        )) {
            mockMvc.perform(get(path).with(req -> {
                req.setRemoteAddr("127.0.0.1");
                return req;
            })).andExpect(status().isOk());
        }

        ReportsOverviewDto before = reportService.getOverview(principal);
        assertEquals(7, before.salesLast7Days().size());
        assertEquals(LocalDate.now(), before.salesLast7Days().get(0).date());
        assertFalse(before.dayClose().isEmpty());

        // Create a dedicated 14K product with 2 pieces so we test 14K + active stock math cleanly
        Product p14k = new Product();
        p14k.setOrganizationId(1L);
        p14k.setBranchId(1L);
        p14k.setSku("RPT-14K-" + System.nanoTime());
        p14k.setName("14K Report Test Ring");
        p14k.setCategory("Ring");
        p14k.setMetalType("GOLD");
        p14k.setPurityCode("14K");
        p14k.setGrossWeight(new BigDecimal("10.000"));
        p14k.setStoneWeight(new BigDecimal("0.000"));
        p14k.setNetWeight(new BigDecimal("10.000"));
        p14k.setAvailableQty(2);
        p14k.setReorderLevel(1);
        p14k.setMakingChargePerGram(new BigDecimal("400.00"));
        p14k.setWastagePercent(new BigDecimal("2.00"));
        p14k.setCostPrice(new BigDecimal("30000.00"));
        p14k.setActive(true);
        p14k = productRepository.saveAndFlush(p14k);

        // Also test stock purchase + supplier payment
        SupplierDto supplier = supplierService.create(
            principal,
            new CreateSupplierRequest("Report Test Bullion " + System.nanoTime(), null, null, null),
            null
        );
        purchaseService.createPurchase(principal, new CreatePurchaseRequest(
            supplier.id(),
            p14k.getId(),
            1,
            new BigDecimal("32000.00"),
            new BigDecimal("10000.00"),
            "BILL-RPT-1",
            null
        ), null);
        supplierService.recordPayment(principal, supplier.id(), new RecordSupplierPaymentRequest(new BigDecimal("5000.00")));

        ReportsOverviewDto afterPurchase = reportService.getOverview(principal);
        StockByPurityDto stock14kBeforeSale = afterPurchase.stockByPurity().stream()
            .filter(s -> "14K".equals(s.purityCode()))
            .findFirst()
            .orElseThrow();
        assertTrue(stock14kBeforeSale.pieces() >= 3);

        SupplierBalanceDto supRow = afterPurchase.supplierBalances().stream()
            .filter(s -> s.supplierId().equals(supplier.id()))
            .findFirst()
            .orElseThrow();
        assertEquals(new BigDecimal("17000.00"), supRow.balanceDue());

        // Create a customer + partial-payment sale using an existing 22K product (CN-006 or NK-001 or BG-002)
        // Use an active product with stock >= 1 and a current gold rate
        Product saleProduct = productRepository.findByOrganizationIdAndBranchIdAndActiveTrueOrderBySkuAsc(1L, 1L)
            .stream()
            .filter(p -> p.getAvailableQty() >= 1 && !"14K".equals(p.getPurityCode()))
            .findFirst()
            .orElseThrow();

        CustomerDto buyer = customerService.create(principal, new CreateCustomerRequest(
            "Report VIP Buyer " + System.nanoTime(),
            "98" + String.format("%08d", Math.abs(System.nanoTime() % 100_000_000L)),
            null,
            null,
            null
        ));

        BigDecimal cashBefore = findMethodAmount(afterPurchase.dayClose(), "CASH");
        BigDecimal upiBefore = findMethodAmount(afterPurchase.dayClose(), "UPI");
        DailySalesDto todayBefore = afterPurchase.salesLast7Days().get(0);

        BigDecimal cashPaid = new BigDecimal("1000.00");
        BigDecimal upiPaid = new BigDecimal("500.00");
        SaleResponse saleRes = saleService.createSale(principal, new CreateSaleRequest(
            buyer.id(),
            false,
            List.of(new SaleLineRequest(saleProduct.getId(), saleProduct.getSku(), 1)),
            BigDecimal.ZERO,
            BigDecimal.ZERO,
            false,
            null,
            null,
            null,
            List.of(
                new PaymentEntryRequest("CASH", cashPaid, null, null),
                new PaymentEntryRequest("UPI", upiPaid, "UTR-RPT-1", null)
            ),
            null,
            null,
            "rpt-sale-" + System.nanoTime()
        ), null);

        BigDecimal expectedInvoiceTotal = saleRes.invoice().invoiceTotal().setScale(2, RoundingMode.HALF_UP);
        BigDecimal expectedBalance = expectedInvoiceTotal.subtract(cashPaid).subtract(upiPaid).setScale(2, RoundingMode.HALF_UP);

        ReportsOverviewDto afterSale = reportService.getOverview(principal);
        assertEquals(cashBefore.add(cashPaid), findMethodAmount(afterSale.dayClose(), "CASH"));
        assertEquals(upiBefore.add(upiPaid), findMethodAmount(afterSale.dayClose(), "UPI"));
        assertEquals(todayBefore.invoiceCount() + 1, afterSale.salesLast7Days().get(0).invoiceCount());
        assertEquals(todayBefore.totalAmount().add(expectedInvoiceTotal), afterSale.salesLast7Days().get(0).totalAmount());

        TopCustomerDto buyerAfterSale = afterSale.topCustomers().stream()
            .filter(c -> c.customerId().equals(buyer.id()))
            .findFirst()
            .orElse(null);
        // If buyer is in top 5 (or check via direct customer query), verify when present
        if (buyerAfterSale != null) {
            assertEquals(expectedInvoiceTotal, buyerAfterSale.totalBought());
            assertEquals(expectedBalance, buyerAfterSale.balanceDue());
        }

        // Record an additional Card payment against the invoice
        BigDecimal cardBefore = findMethodAmount(afterSale.dayClose(), "CARD");
        BigDecimal extraCard = new BigDecimal("250.00");
        if (expectedBalance.compareTo(extraCard) >= 0) {
            paymentService.recordAdditionalPayment(principal, new CreatePaymentRequest(
                saleRes.invoice().id(),
                "CARD",
                extraCard,
                "CARD-RPT-1",
                "Partial settlement"
            ));

            ReportsOverviewDto afterExtraPayment = reportService.getOverview(principal);
            assertEquals(cardBefore.add(extraCard), findMethodAmount(afterExtraPayment.dayClose(), "CARD"));
            TopCustomerDto buyerAfterPay = afterExtraPayment.topCustomers().stream()
                .filter(c -> c.customerId().equals(buyer.id()))
                .findFirst()
                .orElse(null);
            if (buyerAfterPay != null) {
                assertEquals(expectedBalance.subtract(extraCard), buyerAfterPay.balanceDue());
            }
        }
    }

    private static BigDecimal findMethodAmount(List<DayCloseMethodDto> list, String code) {
        return list.stream()
            .filter(m -> code.equals(m.methodCode()))
            .findFirst()
            .map(DayCloseMethodDto::receivedAmount)
            .orElse(BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP));
    }
}
