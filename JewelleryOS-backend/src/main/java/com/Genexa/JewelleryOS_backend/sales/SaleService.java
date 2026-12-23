package com.Genexa.JewelleryOS_backend.sales;

import com.Genexa.JewelleryOS_backend.common.BusinessException;
import com.Genexa.JewelleryOS_backend.common.IndianNumberToWords;
import com.Genexa.JewelleryOS_backend.common.InsufficientStockException;
import com.Genexa.JewelleryOS_backend.common.ResourceNotFoundException;
import com.Genexa.JewelleryOS_backend.customers.Customer;
import com.Genexa.JewelleryOS_backend.customers.CustomerRepository;
import com.Genexa.JewelleryOS_backend.customers.CustomerService;
import com.Genexa.JewelleryOS_backend.exchanges.OldGoldExchange;
import com.Genexa.JewelleryOS_backend.exchanges.OldGoldExchangeService;
import com.Genexa.JewelleryOS_backend.goldrates.GoldRate;
import com.Genexa.JewelleryOS_backend.goldrates.GoldRateService;
import com.Genexa.JewelleryOS_backend.inventory.InventoryMovement;
import com.Genexa.JewelleryOS_backend.inventory.InventoryMovementRepository;
import com.Genexa.JewelleryOS_backend.invoices.*;
import com.Genexa.JewelleryOS_backend.invoices.InvoiceDtos.InvoiceDto;
import com.Genexa.JewelleryOS_backend.organization.Branch;
import com.Genexa.JewelleryOS_backend.organization.BranchRepository;
import com.Genexa.JewelleryOS_backend.organization.Organization;
import com.Genexa.JewelleryOS_backend.organization.OrganizationRepository;
import com.Genexa.JewelleryOS_backend.payments.Payment;
import com.Genexa.JewelleryOS_backend.payments.PaymentMethod;
import com.Genexa.JewelleryOS_backend.payments.PaymentRepository;
import com.Genexa.JewelleryOS_backend.payments.PaymentService;
import com.Genexa.JewelleryOS_backend.products.Product;
import com.Genexa.JewelleryOS_backend.products.ProductRepository;
import com.Genexa.JewelleryOS_backend.sales.BillingCalculationService.LineCalculation;
import com.Genexa.JewelleryOS_backend.sales.SaleDtos.*;
import com.Genexa.JewelleryOS_backend.security.TenantPrincipal;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.util.*;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class SaleService {

    private static final BigDecimal TWO = new BigDecimal("2");

    private final SaleRepository saleRepository;
    private final InvoiceRepository invoiceRepository;
    private final InvoiceSequenceRepository invoiceSequenceRepository;
    private final InvoiceService invoiceService;
    private final ProductRepository productRepository;
    private final InventoryMovementRepository movementRepository;
    private final CustomerService customerService;
    private final CustomerRepository customerRepository;
    private final OrganizationRepository organizationRepository;
    private final BranchRepository branchRepository;
    private final GoldRateService goldRateService;
    private final BillingCalculationService calculationService;
    private final PaymentRepository paymentRepository;
    private final OldGoldExchangeService oldGoldExchangeService;

    public SaleService(
        SaleRepository saleRepository,
        InvoiceRepository invoiceRepository,
        InvoiceSequenceRepository invoiceSequenceRepository,
        InvoiceService invoiceService,
        ProductRepository productRepository,
        InventoryMovementRepository movementRepository,
        CustomerService customerService,
        CustomerRepository customerRepository,
        OrganizationRepository organizationRepository,
        BranchRepository branchRepository,
        GoldRateService goldRateService,
        BillingCalculationService calculationService,
        PaymentRepository paymentRepository,
        OldGoldExchangeService oldGoldExchangeService
    ) {
        this.saleRepository = saleRepository;
        this.invoiceRepository = invoiceRepository;
        this.invoiceSequenceRepository = invoiceSequenceRepository;
        this.invoiceService = invoiceService;
        this.productRepository = productRepository;
        this.movementRepository = movementRepository;
        this.customerService = customerService;
        this.customerRepository = customerRepository;
        this.organizationRepository = organizationRepository;
        this.branchRepository = branchRepository;
        this.goldRateService = goldRateService;
        this.calculationService = calculationService;
        this.paymentRepository = paymentRepository;
        this.oldGoldExchangeService = oldGoldExchangeService;
    }

    @Transactional
    public SaleResponse createSale(TenantPrincipal principal, CreateSaleRequest req, String headerIdempotencyKey) {
        String idempotencyKey = resolveIdempotencyKey(req.idempotencyKey(), headerIdempotencyKey);
        if (idempotencyKey != null) {
            Optional<Sale> existing = saleRepository.findByOrganizationIdAndIdempotencyKey(principal.organizationId(), idempotencyKey);
            if (existing.isPresent()) {
                Invoice existingInv = invoiceRepository.findBySaleIdAndOrganizationId(existing.get().getId(), principal.organizationId())
                    .orElseThrow(() -> new ResourceNotFoundException("Invoice missing for sale " + existing.get().getId()));
                return new SaleResponse(toSummary(existing.get(), existingInv), invoiceService.toDto(existingInv, principal.organizationId()));
            }
        }

        Organization org = organizationRepository.findByIdAndActiveTrue(principal.organizationId())
            .orElseThrow(() -> new ResourceNotFoundException("Organization not found"));
        Branch branch = branchRepository.findByIdAndOrganizationIdAndActiveTrue(principal.branchId(), org.getId())
            .orElseThrow(() -> new ResourceNotFoundException("Branch not found"));

        Customer customer = customerService.resolveOrCreateWalkIn(principal, req.customerId(), req.walkInCustomer());

        // Merge duplicate SKUs in deterministic sorted order to avoid deadlocks on pessimistic row locks
        Map<String, Integer> requestedQuantities = new TreeMap<>();
        for (SaleLineRequest line : req.items()) {
            String sku = line.sku().trim().toUpperCase(Locale.ROOT);
            requestedQuantities.merge(sku, line.quantity(), Integer::sum);
        }

        Map<String, GoldRate> rates = goldRateService.getCurrentRateMap(org.getId());
        BigDecimal discountPct = req.discountPercent() == null ? BigDecimal.ZERO : req.discountPercent();
        BigDecimal extraCharges = req.additionalCharges() == null
            ? BigDecimal.ZERO
            : req.additionalCharges().setScale(2, RoundingMode.HALF_UP);

        List<LockedLine> lockedLines = new ArrayList<>();
        BigDecimal subtotal = BigDecimal.ZERO;
        BigDecimal discountAmount = BigDecimal.ZERO;
        BigDecimal taxableAmount = BigDecimal.ZERO;
        BigDecimal gstAmount = BigDecimal.ZERO;
        BigDecimal roundOff = BigDecimal.ZERO;
        BigDecimal itemsTotal = BigDecimal.ZERO;

        for (Map.Entry<String, Integer> entry : requestedQuantities.entrySet()) {
            String sku = entry.getKey();
            int qty = entry.getValue();

            Product product = productRepository.findBySkuForUpdate(org.getId(), branch.getId(), sku)
                .orElseThrow(() -> new ResourceNotFoundException("Product SKU not found in branch inventory: " + sku));

            if (product.getAvailableQty() < qty) {
                throw new InsufficientStockException(
                    "Insufficient stock for " + product.getSku() + " (" + product.getName() + "): requested "
                        + qty + ", available " + product.getAvailableQty());
            }

            GoldRate rate = rates.get(product.getPurityCode().toUpperCase(Locale.ROOT));
            if (rate == null) {
                throw new BusinessException(HttpStatus.UNPROCESSABLE_ENTITY, "MISSING_RATE",
                    "Current gold rate not configured for purity: " + product.getPurityCode());
            }

            BigDecimal effectiveGstPct = product.getTaxRatePercent() != null ? product.getTaxRatePercent() : org.getGstRatePct();
            LineCalculation calc = calculationService.calculateLine(product, rate.getRatePerGram(), discountPct, effectiveGstPct, qty);

            lockedLines.add(new LockedLine(product, qty, calc));
            subtotal = subtotal.add(calc.lineSubtotal());
            discountAmount = discountAmount.add(calc.lineDiscount());
            taxableAmount = taxableAmount.add(calc.lineTaxable());
            gstAmount = gstAmount.add(calc.lineGst());
            roundOff = roundOff.add(calc.lineRoundOff());
            itemsTotal = itemsTotal.add(calc.lineTotal());
        }

        BigDecimal invoiceTotal = itemsTotal.add(extraCharges).setScale(2, RoundingMode.HALF_UP);
        boolean interstate = Boolean.TRUE.equals(req.interstate());
        BigDecimal cgst = interstate ? BigDecimal.ZERO.setScale(2, RoundingMode.UNNECESSARY) : gstAmount.divide(TWO, 2, RoundingMode.HALF_UP);
        BigDecimal sgst = interstate ? BigDecimal.ZERO.setScale(2, RoundingMode.UNNECESSARY) : gstAmount.subtract(cgst).setScale(2, RoundingMode.HALF_UP);
        BigDecimal igst = interstate ? gstAmount.setScale(2, RoundingMode.HALF_UP) : BigDecimal.ZERO.setScale(2, RoundingMode.UNNECESSARY);

        // Old gold exchange calculation (if selected)
        OldGoldExchange savedExchange = null;
        BigDecimal oldGoldAmount = BigDecimal.ZERO.setScale(2, RoundingMode.UNNECESSARY);
        if (req.oldGoldExchange() != null) {
            savedExchange = oldGoldExchangeService.createExchangeRecord(
                principal, req.oldGoldExchange(), customer.getId(), null, null);
            oldGoldAmount = savedExchange.getFinalExchangeAmount();
        }

        BigDecimal netPayable = invoiceTotal.subtract(oldGoldAmount).setScale(2, RoundingMode.HALF_UP);

        // Resolve payments (single payment field or split payment entries)
        List<PaymentEntryRequest> paymentEntries = resolvePaymentEntries(req, netPayable);
        BigDecimal totalReceived = paymentEntries.stream()
            .map(p -> p.amount().setScale(2, RoundingMode.HALF_UP))
            .reduce(BigDecimal.ZERO, BigDecimal::add)
            .setScale(2, RoundingMode.HALF_UP);

        if (netPayable.compareTo(BigDecimal.ZERO) > 0 && totalReceived.compareTo(netPayable) > 0) {
            throw new BusinessException("Amount received (" + totalReceived + ") cannot exceed net payable (" + netPayable + ")");
        }
        if (netPayable.compareTo(BigDecimal.ZERO) <= 0 && totalReceived.compareTo(BigDecimal.ZERO) > 0) {
            throw new BusinessException("No payment is required when old gold exchange covers the entire invoice total");
        }

        BigDecimal balanceDue = netPayable.subtract(totalReceived).setScale(2, RoundingMode.HALF_UP);
        String paymentStatus = PaymentService.resolveStatus(netPayable, totalReceived, balanceDue).name();

        Instant now = Instant.now();

        Sale sale = new Sale();
        sale.setOrganizationId(org.getId());
        sale.setBranchId(branch.getId());
        sale.setCustomerId(customer.getId());
        sale.setCustomerNameSnapshot(customer.getName());
        sale.setCustomerMobileSnapshot(customer.getMobile());
        sale.setIdempotencyKey(idempotencyKey);
        sale.setSaleDate(now);
        sale.setSubtotal(subtotal.setScale(2, RoundingMode.HALF_UP));
        sale.setDiscountPercent(discountPct.setScale(2, RoundingMode.HALF_UP));
        sale.setDiscountAmount(discountAmount.setScale(2, RoundingMode.HALF_UP));
        sale.setAdditionalCharges(extraCharges);
        sale.setTaxableAmount(taxableAmount.setScale(2, RoundingMode.HALF_UP));
        sale.setCgstAmount(cgst);
        sale.setSgstAmount(sgst);
        sale.setIgstAmount(igst);
        sale.setGstAmount(gstAmount.setScale(2, RoundingMode.HALF_UP));
        sale.setRoundOff(roundOff.setScale(2, RoundingMode.HALF_UP));
        sale.setGrossTotal(invoiceTotal);
        sale.setOldGoldExchangeAmount(oldGoldAmount);
        sale.setNetPayableTotal(netPayable);
        sale.setAmountReceived(totalReceived);
        sale.setBalanceDue(balanceDue);
        sale.setPaymentStatus(paymentStatus);
        sale.setInterstate(interstate);
        sale.setStatus("COMPLETED");
        sale.setNotes(req.notes());
        sale.setCreatedBy(principal.userId());
        Sale savedSale = saleRepository.save(sale);

        String invoiceNumber = allocateInvoiceNumber(org);

        Invoice invoice = new Invoice();
        invoice.setOrganizationId(org.getId());
        invoice.setBranchId(branch.getId());
        invoice.setSaleId(savedSale.getId());
        invoice.setCustomerId(customer.getId());
        invoice.setInvoiceNumber(invoiceNumber);
        invoice.setIssuedAt(now);
        invoice.setBusinessName(org.getName());
        invoice.setBusinessGstin(org.getGstin());
        invoice.setBusinessAddress(org.getAddress());
        invoice.setBusinessPhone(org.getPhone());
        invoice.setBusinessEmail(org.getEmail());
        invoice.setBusinessLogoUrl(org.getLogoUrl());
        invoice.setBranchName(branch.getName());
        invoice.setBranchAddress(branch.getAddress());
        invoice.setCustomerName(customer.getName());
        invoice.setCustomerMobile(customer.getMobile());
        invoice.setCustomerAddress(customer.getAddress());
        invoice.setCustomerGstin(customer.getGstin());
        invoice.setSubtotal(savedSale.getSubtotal());
        invoice.setDiscountPercent(savedSale.getDiscountPercent());
        invoice.setDiscountAmount(savedSale.getDiscountAmount());
        invoice.setOldGoldAmount(oldGoldAmount);
        invoice.setTaxableAmount(savedSale.getTaxableAmount());
        invoice.setCgstAmount(cgst);
        invoice.setSgstAmount(sgst);
        invoice.setIgstAmount(igst);
        invoice.setGstAmount(savedSale.getGstAmount());
        invoice.setAdditionalCharges(extraCharges);
        invoice.setRoundOff(savedSale.getRoundOff());
        invoice.setInvoiceTotal(invoiceTotal);
        invoice.setNetPayable(netPayable);
        invoice.setAmountReceived(totalReceived);
        invoice.setBalanceDue(balanceDue);
        invoice.setPaymentStatus(paymentStatus);
        invoice.setAmountInWords(IndianNumberToWords.convert(netPayable));
        invoice.setTermsAndConditions(org.getInvoiceTerms());

        for (LockedLine line : lockedLines) {
            Product p = line.product();
            LineCalculation c = line.calc();
            InvoiceItem item = new InvoiceItem();
            item.setProductId(p.getId());
            item.setSku(p.getSku());
            item.setBarcode(p.getBarcode());
            item.setProductName(p.getName());
            item.setCategory(p.getCategory());
            item.setMetalType(p.getMetalType());
            item.setPurityCode(p.getPurityCode());
            item.setHsnCode(p.getHsnCode());
            item.setQuantity(line.quantity());
            item.setGrossWeight(c.grossWeight());
            item.setStoneWeight(c.stoneWeight());
            item.setNetWeight(c.netWeight());
            item.setGoldRate(c.goldRate());
            item.setMetalAmount(c.metalAmount());
            item.setMakingChargePerGram(c.makingChargePerGram());
            item.setMakingAmount(c.makingAmount());
            item.setWastagePercent(c.wastagePercent());
            item.setWastageAmount(c.wastageAmount());
            item.setStoneCharges(c.stoneCharges());
            item.setAdditionalCharges(c.additionalCharges());
            item.setUnitSubtotal(c.unitSubtotal());
            item.setDiscountPercent(c.discountPercent());
            item.setDiscountAmount(c.lineDiscount());
            item.setTaxableAmount(c.lineTaxable());
            item.setGstPercent(c.gstPercent());
            item.setGstAmount(c.lineGst());
            item.setRoundOff(c.lineRoundOff());
            item.setUnitTotal(c.unitTotal());
            item.setLineTotal(c.lineTotal());
            invoice.addItem(item);
        }

        Invoice savedInvoice = invoiceRepository.save(invoice);

        // Link old gold exchange to sale & invoice
        if (savedExchange != null) {
            savedExchange.setSaleId(savedSale.getId());
            savedExchange.setInvoiceId(savedInvoice.getId());
        }

        // Persist payments
        for (PaymentEntryRequest entry : paymentEntries) {
            Payment payment = new Payment();
            payment.setOrganizationId(org.getId());
            payment.setBranchId(branch.getId());
            payment.setSaleId(savedSale.getId());
            payment.setInvoiceId(savedInvoice.getId());
            payment.setCustomerId(customer.getId());
            payment.setPaymentMethod(PaymentMethod.fromString(entry.paymentMethod()).name());
            payment.setAmount(entry.amount().setScale(2, RoundingMode.HALF_UP));
            payment.setReferenceNumber(entry.referenceNumber() == null ? null : entry.referenceNumber().trim());
            payment.setPaymentDate(now);
            payment.setNotes(entry.notes());
            payment.setCreatedBy(principal.userId());
            paymentRepository.save(payment);
        }

        // Deduct inventory stock & write audit movements
        for (LockedLine line : lockedLines) {
            Product p = line.product();
            int before = p.getAvailableQty();
            int after = before - line.quantity();
            p.setAvailableQty(after);
            p.setUpdatedAt(now);
            productRepository.save(p);

            InventoryMovement mv = new InventoryMovement();
            mv.setOrganizationId(org.getId());
            mv.setBranchId(branch.getId());
            mv.setProductId(p.getId());
            mv.setMovementType("SALE");
            mv.setQuantityDelta(-line.quantity());
            mv.setQtyBefore(before);
            mv.setQtyAfter(after);
            mv.setReferenceType("INVOICE");
            mv.setReferenceId(savedInvoice.getId());
            mv.setNotes("Sold on invoice " + savedInvoice.getInvoiceNumber());
            mv.setCreatedBy(principal.userId());
            movementRepository.save(mv);
        }

        // Update customer balance & total spent
        if (!customer.isWalkIn()) {
            customer.setBalance(customer.getBalance().add(balanceDue).setScale(2, RoundingMode.HALF_UP));
            customer.setTotalSpent(customer.getTotalSpent().add(invoiceTotal).setScale(2, RoundingMode.HALF_UP));
            customer.setUpdatedAt(now);
            customerRepository.save(customer);
        }

        InvoiceDto invoiceDto = invoiceService.toDto(savedInvoice, org.getId());
        return new SaleResponse(toSummary(savedSale, savedInvoice), invoiceDto);
    }

    @Transactional(readOnly = true)
    public List<SaleSummaryDto> listSales(Long organizationId) {
        return saleRepository.findByOrganizationIdOrderBySaleDateDescIdDesc(organizationId)
            .stream()
            .map(s -> {
                Invoice inv = invoiceRepository.findBySaleIdAndOrganizationId(s.getId(), organizationId).orElse(null);
                return toSummary(s, inv);
            })
            .toList();
    }

    @Transactional(readOnly = true)
    public SaleResponse getSale(Long organizationId, Long saleId) {
        Sale sale = saleRepository.findByIdAndOrganizationId(saleId, organizationId)
            .orElseThrow(() -> new ResourceNotFoundException("Sale not found: " + saleId));
        Invoice inv = invoiceRepository.findBySaleIdAndOrganizationId(sale.getId(), organizationId)
            .orElseThrow(() -> new ResourceNotFoundException("Invoice not found for sale: " + saleId));
        return new SaleResponse(toSummary(sale, inv), invoiceService.toDto(inv, organizationId));
    }

    private List<PaymentEntryRequest> resolvePaymentEntries(CreateSaleRequest req, BigDecimal netPayable) {
        if (req.payments() != null && !req.payments().isEmpty()) {
            for (PaymentEntryRequest p : req.payments()) {
                PaymentMethod.fromString(p.paymentMethod());
            }
            return req.payments();
        }
        BigDecimal received = req.amountReceived() != null
            ? req.amountReceived().setScale(2, RoundingMode.HALF_UP)
            : (netPayable.compareTo(BigDecimal.ZERO) > 0 ? netPayable : BigDecimal.ZERO.setScale(2, RoundingMode.UNNECESSARY));
        if (received.compareTo(BigDecimal.ZERO) <= 0) {
            return List.of();
        }
        PaymentMethod method = PaymentMethod.fromString(req.paymentMethod());
        return List.of(new PaymentEntryRequest(method.name(), received, req.paymentReference(), null));
    }

    private String allocateInvoiceNumber(Organization org) {
        InvoiceSequence seq = invoiceSequenceRepository.findByOrganizationIdForUpdate(org.getId())
            .orElseGet(() -> {
                InvoiceSequence created = new InvoiceSequence();
                created.setOrganizationId(org.getId());
                created.setNextSeq(1L);
                return invoiceSequenceRepository.save(created);
            });
        long num = seq.getNextSeq();
        seq.setNextSeq(num + 1);
        invoiceSequenceRepository.save(seq);
        String prefix = org.getInvoicePrefix() == null || org.getInvoicePrefix().isBlank() ? "INV" : org.getInvoicePrefix().trim();
        return String.format("%s-%04d", prefix, num);
    }

    private String resolveIdempotencyKey(String bodyKey, String headerKey) {
        String k = (headerKey != null && !headerKey.isBlank()) ? headerKey : bodyKey;
        if (k == null || k.isBlank()) return null;
        return k.trim();
    }

    private SaleSummaryDto toSummary(Sale s, Invoice inv) {
        return new SaleSummaryDto(
            s.getId(),
            inv != null ? inv.getInvoiceNumber() : null,
            inv != null ? inv.getId() : null,
            s.getCustomerId(),
            s.getCustomerNameSnapshot(),
            s.getCustomerMobileSnapshot(),
            s.getSaleDate(),
            s.getSubtotal(),
            s.getDiscountPercent(),
            s.getDiscountAmount(),
            s.getGstAmount(),
            s.getGrossTotal(),
            s.getOldGoldExchangeAmount(),
            s.getNetPayableTotal(),
            s.getAmountReceived(),
            s.getBalanceDue(),
            s.getPaymentStatus(),
            s.getStatus()
        );
    }

    private record LockedLine(Product product, int quantity, LineCalculation calc) {}
}
