package com.Genexa.JewelleryOS_backend;

import static org.junit.jupiter.api.Assertions.*;

import com.Genexa.JewelleryOS_backend.customers.CustomerDtos.CreateCustomerRequest;
import com.Genexa.JewelleryOS_backend.customers.CustomerDtos.CustomerDto;
import com.Genexa.JewelleryOS_backend.customers.CustomerService;
import com.Genexa.JewelleryOS_backend.exchanges.ExchangeDtos.OldGoldExchangeRequest;
import com.Genexa.JewelleryOS_backend.inventory.InventoryService;
import com.Genexa.JewelleryOS_backend.inventory.ProductDto;
import com.Genexa.JewelleryOS_backend.invoices.InvoiceDtos.InvoiceDto;
import com.Genexa.JewelleryOS_backend.invoices.InvoicePdfService;
import com.Genexa.JewelleryOS_backend.invoices.InvoiceService;
import com.Genexa.JewelleryOS_backend.payments.PaymentDtos.CreatePaymentRequest;
import com.Genexa.JewelleryOS_backend.payments.PaymentService;
import com.Genexa.JewelleryOS_backend.products.ProductRepository;
import com.Genexa.JewelleryOS_backend.sales.SaleDtos.CreateSaleRequest;
import com.Genexa.JewelleryOS_backend.sales.SaleDtos.SaleLineRequest;
import com.Genexa.JewelleryOS_backend.sales.SaleDtos.SaleResponse;
import com.Genexa.JewelleryOS_backend.sales.SaleService;
import com.Genexa.JewelleryOS_backend.security.AuthDtos.AuthResponse;
import com.Genexa.JewelleryOS_backend.security.AuthDtos.LoginRequest;
import com.Genexa.JewelleryOS_backend.security.AuthService;
import com.Genexa.JewelleryOS_backend.security.JwtService;
import com.Genexa.JewelleryOS_backend.security.TenantPrincipal;
import java.math.BigDecimal;
import java.util.List;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

@SpringBootTest
@EnabledIfEnvironmentVariable(named = "DB_PASSWORD", matches = ".+")
class NewSalePostgresIntegrationTest {

    @Autowired private AuthService authService;
    @Autowired private JwtService jwtService;
    @Autowired private CustomerService customerService;
    @Autowired private InventoryService inventoryService;
    @Autowired private SaleService saleService;
    @Autowired private InvoiceService invoiceService;
    @Autowired private InvoicePdfService invoicePdfService;
    @Autowired private PaymentService paymentService;
    @Autowired private ProductRepository productRepository;

    @Test
    void executesFullEndToEndSaleFlowAndTenantIsolationAgainstPostgres() throws Exception {
        AuthResponse auth = authService.login(new LoginRequest("admin", "Admin@123"));
        TenantPrincipal principal = jwtService.parseToken(auth.token());

        // Customer list & search
        List<CustomerDto> customers = customerService.listAll(principal.organizationId());
        assertFalse(customers.isEmpty());
        CustomerDto created = customerService.create(principal, new CreateCustomerRequest(
            "Integration Test Buyer", "9899" + String.valueOf(System.currentTimeMillis()).substring(7),
            "buyer@example.com", "Mumbai", null
        ));
        assertNotNull(created.id());

        // SKU lookup
        ProductDto bangle = inventoryService.getBySkuOrBarcode(principal, "BG-002");
        int initialStock = bangle.availableQty();
        assertTrue(initialStock >= 2);

        // Sale with discount + partial payment + old gold exchange + idempotency
        String idemKey = "it-sale-" + System.currentTimeMillis();
        CreateSaleRequest saleReq = new CreateSaleRequest(
            created.id(), false,
            List.of(new SaleLineRequest(bangle.id(), "BG-002", 1)),
            new BigDecimal("2.00"), BigDecimal.ZERO, false,
            "UPI", new BigDecimal("20000.00"), "UTR-IT-001",
            null,
            new OldGoldExchangeRequest(created.id(), new BigDecimal("5.000"), new BigDecimal("0.500"),
                916, "22K Old", "Touchstone Verified", new BigDecimal("2.00"), "Test OG"),
            "Integration sale", idemKey
        );

        SaleResponse res1 = saleService.createSale(principal, saleReq, null);
        SaleResponse res2 = saleService.createSale(principal, saleReq, null);
        assertEquals(res1.invoice().invoiceNumber(), res2.invoice().invoiceNumber());
        assertEquals("PARTIALLY_PAID", res1.sale().paymentStatus());

        // Stock deducted exactly once
        ProductDto afterSale = inventoryService.getBySkuOrBarcode(principal, "BG-002");
        assertEquals(initialStock - 1, afterSale.availableQty());

        // Reopen invoice by number and generate PDF
        InvoiceDto reopened = invoiceService.getByNumber(principal.organizationId(), res1.invoice().invoiceNumber());
        assertEquals(res1.invoice().id(), reopened.id());
        byte[] pdf = invoicePdfService.generatePdf(reopened);
        assertEquals("%PDF", new String(pdf, 0, 4));

        // Additional payment clears balance
        paymentService.recordAdditionalPayment(principal, new CreatePaymentRequest(
            reopened.id(), "CASH", reopened.balanceDue(), null, "Final settlement"
        ));
        InvoiceDto settled = invoiceService.getById(principal.organizationId(), reopened.id());
        assertEquals("PAID", settled.paymentStatus());
        assertEquals(0, settled.balanceDue().compareTo(BigDecimal.ZERO));

        // Tenant isolation: org 2 cannot read org 1's invoice
        AuthResponse org2Auth = authService.login(new LoginRequest("royal_admin", "Admin@123"));
        TenantPrincipal org2 = jwtService.parseToken(org2Auth.token());
        assertThrows(RuntimeException.class, () -> invoiceService.getById(org2.organizationId(), reopened.id()));

        // Concurrent stock deduction test on CN-006 (requesting full remaining qty from 2 threads simultaneously)
        ProductDto coin = inventoryService.getBySkuOrBarcode(principal, "CN-006");
        int qty = coin.availableQty();
        if (qty >= 1) {
            ExecutorService pool = Executors.newFixedThreadPool(2);
            CountDownLatch ready = new CountDownLatch(2);
            CountDownLatch go = new CountDownLatch(1);
            AtomicInteger wins = new AtomicInteger();
            AtomicInteger fails = new AtomicInteger();

            Runnable task = () -> {
                ready.countDown();
                try {
                    go.await();
                    saleService.createSale(principal, new CreateSaleRequest(
                        null, true, List.of(new SaleLineRequest(coin.id(), "CN-006", qty)),
                        BigDecimal.ZERO, BigDecimal.ZERO, false, "CASH", null, null, null, null, null, null
                    ), null);
                    wins.incrementAndGet();
                } catch (Exception e) {
                    fails.incrementAndGet();
                }
            };
            Future<?> f1 = pool.submit(task);
            Future<?> f2 = pool.submit(task);
            ready.await(5, TimeUnit.SECONDS);
            go.countDown();
            f1.get(15, TimeUnit.SECONDS);
            f2.get(15, TimeUnit.SECONDS);
            pool.shutdown();

            assertEquals(1, wins.get());
            assertEquals(1, fails.get());
        }
    }
}
