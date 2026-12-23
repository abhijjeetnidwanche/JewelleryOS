package com.Genexa.JewelleryOS_backend.sales;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import com.Genexa.JewelleryOS_backend.common.BusinessException;
import com.Genexa.JewelleryOS_backend.common.InsufficientStockException;
import com.Genexa.JewelleryOS_backend.customers.Customer;
import com.Genexa.JewelleryOS_backend.customers.CustomerRepository;
import com.Genexa.JewelleryOS_backend.customers.CustomerService;
import com.Genexa.JewelleryOS_backend.exchanges.OldGoldExchangeRepository;
import com.Genexa.JewelleryOS_backend.exchanges.OldGoldExchangeService;
import com.Genexa.JewelleryOS_backend.goldrates.GoldRate;
import com.Genexa.JewelleryOS_backend.goldrates.GoldRateRepository;
import com.Genexa.JewelleryOS_backend.goldrates.GoldRateService;
import com.Genexa.JewelleryOS_backend.inventory.InventoryMovement;
import com.Genexa.JewelleryOS_backend.inventory.InventoryMovementRepository;
import com.Genexa.JewelleryOS_backend.invoices.*;
import com.Genexa.JewelleryOS_backend.organization.Branch;
import com.Genexa.JewelleryOS_backend.organization.BranchRepository;
import com.Genexa.JewelleryOS_backend.organization.Organization;
import com.Genexa.JewelleryOS_backend.organization.OrganizationRepository;
import com.Genexa.JewelleryOS_backend.payments.Payment;
import com.Genexa.JewelleryOS_backend.payments.PaymentRepository;
import com.Genexa.JewelleryOS_backend.products.Product;
import com.Genexa.JewelleryOS_backend.products.ProductRepository;
import com.Genexa.JewelleryOS_backend.sales.SaleDtos.CreateSaleRequest;
import com.Genexa.JewelleryOS_backend.sales.SaleDtos.SaleLineRequest;
import com.Genexa.JewelleryOS_backend.sales.SaleDtos.SaleResponse;
import com.Genexa.JewelleryOS_backend.security.TenantPrincipal;
import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class SaleServiceUnitTest {

    @Mock private SaleRepository saleRepository;
    @Mock private InvoiceRepository invoiceRepository;
    @Mock private InvoiceSequenceRepository invoiceSequenceRepository;
    @Mock private ProductRepository productRepository;
    @Mock private InventoryMovementRepository movementRepository;
    @Mock private CustomerRepository customerRepository;
    @Mock private OrganizationRepository organizationRepository;
    @Mock private BranchRepository branchRepository;
    @Mock private GoldRateRepository goldRateRepository;
    @Mock private PaymentRepository paymentRepository;
    @Mock private OldGoldExchangeRepository exchangeRepository;

    private SaleService saleService;
    private TenantPrincipal principal;
    private Organization org;
    private Branch branch;
    private Customer customer;
    private Product product;
    private GoldRate rate22K;

    @BeforeEach
    void setUp() {
        BillingCalculationService calc = new BillingCalculationService();
        GoldRateService rateService = new GoldRateService(goldRateRepository);
        CustomerService custService = new CustomerService(customerRepository);
        InvoiceService invService = new InvoiceService(invoiceRepository, paymentRepository, exchangeRepository);
        OldGoldExchangeService ogService = new OldGoldExchangeService(exchangeRepository, rateService, custService, calc);

        saleService = new SaleService(
            saleRepository, invoiceRepository, invoiceSequenceRepository, invService,
            productRepository, movementRepository, custService, customerRepository,
            organizationRepository, branchRepository, rateService, calc, paymentRepository, ogService
        );

        principal = new TenantPrincipal(1L, "admin", "Showroom Admin", 1L, 1L, "ADMIN");

        org = new Organization();
        org.setId(1L);
        org.setName("My Jewellers");
        org.setGstRatePct(new BigDecimal("3.00"));
        org.setInvoicePrefix("INV");

        branch = new Branch();
        branch.setId(1L);
        branch.setOrganizationId(1L);
        branch.setName("Main Showroom");

        customer = new Customer();
        customer.setId(2L);
        customer.setOrganizationId(1L);
        customer.setName("Aarav Sharma");
        customer.setMobile("9820112233");
        customer.setBalance(BigDecimal.ZERO);
        customer.setTotalSpent(BigDecimal.ZERO);

        product = new Product();
        product.setId(1L);
        product.setOrganizationId(1L);
        product.setBranchId(1L);
        product.setSku("NK-001");
        product.setName("Temple necklace");
        product.setMetalType("GOLD");
        product.setPurityCode("22K");
        product.setGrossWeight(new BigDecimal("18.500"));
        product.setStoneWeight(new BigDecimal("2.000"));
        product.setNetWeight(new BigDecimal("16.500"));
        product.setAvailableQty(2);
        product.setMakingChargePerGram(new BigDecimal("500.00"));
        product.setWastagePercent(new BigDecimal("3.00"));
        product.setStoneCharges(new BigDecimal("25000.00"));
        product.setAdditionalCharges(BigDecimal.ZERO);

        rate22K = new GoldRate();
        rate22K.setOrganizationId(1L);
        rate22K.setPurityCode("22K");
        rate22K.setRatePerGram(new BigDecimal("7000.00"));
    }

    @Test
    void createsSaleWithPartialPaymentAndDeductsStock() {
        when(saleRepository.findByOrganizationIdAndIdempotencyKey(1L, "k1")).thenReturn(Optional.empty());
        when(organizationRepository.findByIdAndActiveTrue(1L)).thenReturn(Optional.of(org));
        when(branchRepository.findByIdAndOrganizationIdAndActiveTrue(1L, 1L)).thenReturn(Optional.of(branch));
        when(customerRepository.findByIdAndOrganizationIdAndActiveTrue(2L, 1L)).thenReturn(Optional.of(customer));
        when(goldRateRepository.findByOrganizationIdAndCurrentTrueOrderByTouchPerMilleDesc(1L)).thenReturn(List.of(rate22K));
        when(productRepository.findBySkuForUpdate(1L, 1L, "NK-001")).thenReturn(Optional.of(product));

        InvoiceSequence seq = new InvoiceSequence();
        seq.setOrganizationId(1L);
        seq.setNextSeq(1L);
        when(invoiceSequenceRepository.findByOrganizationIdForUpdate(1L)).thenReturn(Optional.of(seq));
        when(saleRepository.save(any(Sale.class))).thenAnswer(inv -> {
            Sale s = inv.getArgument(0);
            s.setId(100L);
            return s;
        });
        when(invoiceRepository.save(any(Invoice.class))).thenAnswer(inv -> {
            Invoice i = inv.getArgument(0);
            i.setId(200L);
            return i;
        });
        when(paymentRepository.save(any(Payment.class))).thenAnswer(inv -> inv.getArgument(0));
        when(paymentRepository.findByOrganizationIdAndInvoiceIdOrderByPaymentDateAscIdAsc(1L, 200L)).thenReturn(List.of());
        when(exchangeRepository.findBySaleIdAndOrganizationId(100L, 1L)).thenReturn(Optional.empty());

        CreateSaleRequest req = new CreateSaleRequest(
            2L, false,
            List.of(new SaleLineRequest(1L, "NK-001", 1)),
            BigDecimal.ZERO, BigDecimal.ZERO, false,
            "UPI", new BigDecimal("100000.00"), "UTR9988",
            null, null, "Test partial", "k1"
        );

        SaleResponse res = saleService.createSale(principal, req, null);

        assertEquals("INV-0001", res.sale().invoiceNumber());
        assertEquals(new BigDecimal("156781.00"), res.sale().netPayableTotal());
        assertEquals(new BigDecimal("100000.00"), res.sale().amountReceived());
        assertEquals(new BigDecimal("56781.00"), res.sale().balanceDue());
        assertEquals("PARTIALLY_PAID", res.sale().paymentStatus());

        assertEquals(1, product.getAvailableQty());
        assertEquals(new BigDecimal("56781.00"), customer.getBalance());
        assertEquals(new BigDecimal("156781.00"), customer.getTotalSpent());

        ArgumentCaptor<InventoryMovement> mvCaptor = ArgumentCaptor.forClass(InventoryMovement.class);
        verify(movementRepository).save(mvCaptor.capture());
        assertEquals(-1, mvCaptor.getValue().getQuantityDelta());
        assertEquals(2, mvCaptor.getValue().getQtyBefore());
        assertEquals(1, mvCaptor.getValue().getQtyAfter());
    }

    @Test
    void rejectsInsufficientStockWithoutSavingSale() {
        when(organizationRepository.findByIdAndActiveTrue(1L)).thenReturn(Optional.of(org));
        when(branchRepository.findByIdAndOrganizationIdAndActiveTrue(1L, 1L)).thenReturn(Optional.of(branch));
        when(customerRepository.findByIdAndOrganizationIdAndActiveTrue(2L, 1L)).thenReturn(Optional.of(customer));
        when(goldRateRepository.findByOrganizationIdAndCurrentTrueOrderByTouchPerMilleDesc(1L)).thenReturn(List.of(rate22K));
        when(productRepository.findBySkuForUpdate(1L, 1L, "NK-001")).thenReturn(Optional.of(product));

        CreateSaleRequest req = new CreateSaleRequest(
            2L, false,
            List.of(new SaleLineRequest(1L, "NK-001", 5)),
            BigDecimal.ZERO, BigDecimal.ZERO, false,
            "CASH", null, null, null, null, null, null
        );

        assertThrows(InsufficientStockException.class, () -> saleService.createSale(principal, req, null));
        verify(saleRepository, never()).save(any());
        assertEquals(2, product.getAvailableQty());
    }

    @Test
    void rejectsOverpaymentBeyondNetPayable() {
        when(organizationRepository.findByIdAndActiveTrue(1L)).thenReturn(Optional.of(org));
        when(branchRepository.findByIdAndOrganizationIdAndActiveTrue(1L, 1L)).thenReturn(Optional.of(branch));
        when(customerRepository.findByIdAndOrganizationIdAndActiveTrue(2L, 1L)).thenReturn(Optional.of(customer));
        when(goldRateRepository.findByOrganizationIdAndCurrentTrueOrderByTouchPerMilleDesc(1L)).thenReturn(List.of(rate22K));
        when(productRepository.findBySkuForUpdate(1L, 1L, "NK-001")).thenReturn(Optional.of(product));

        CreateSaleRequest req = new CreateSaleRequest(
            2L, false,
            List.of(new SaleLineRequest(1L, "NK-001", 1)),
            BigDecimal.ZERO, BigDecimal.ZERO, false,
            "CASH", new BigDecimal("200000.00"), null, null, null, null, null
        );

        assertThrows(BusinessException.class, () -> saleService.createSale(principal, req, null));
        verify(saleRepository, never()).save(any());
    }
}
