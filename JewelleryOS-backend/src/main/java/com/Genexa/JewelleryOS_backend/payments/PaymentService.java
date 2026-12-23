package com.Genexa.JewelleryOS_backend.payments;

import com.Genexa.JewelleryOS_backend.common.BusinessException;
import com.Genexa.JewelleryOS_backend.common.ResourceNotFoundException;
import com.Genexa.JewelleryOS_backend.customers.Customer;
import com.Genexa.JewelleryOS_backend.customers.CustomerRepository;
import com.Genexa.JewelleryOS_backend.invoices.Invoice;
import com.Genexa.JewelleryOS_backend.invoices.InvoiceRepository;
import com.Genexa.JewelleryOS_backend.payments.PaymentDtos.CreatePaymentRequest;
import com.Genexa.JewelleryOS_backend.payments.PaymentDtos.PaymentDto;
import com.Genexa.JewelleryOS_backend.sales.Sale;
import com.Genexa.JewelleryOS_backend.sales.SaleRepository;
import com.Genexa.JewelleryOS_backend.security.TenantPrincipal;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class PaymentService {

    private final PaymentRepository paymentRepository;
    private final InvoiceRepository invoiceRepository;
    private final SaleRepository saleRepository;
    private final CustomerRepository customerRepository;

    public PaymentService(
        PaymentRepository paymentRepository,
        InvoiceRepository invoiceRepository,
        SaleRepository saleRepository,
        CustomerRepository customerRepository
    ) {
        this.paymentRepository = paymentRepository;
        this.invoiceRepository = invoiceRepository;
        this.saleRepository = saleRepository;
        this.customerRepository = customerRepository;
    }

    @Transactional(readOnly = true)
    public List<PaymentDto> listByInvoice(Long organizationId, Long invoiceId) {
        invoiceRepository.findByIdAndOrganizationId(invoiceId, organizationId)
            .orElseThrow(() -> new ResourceNotFoundException("Invoice not found: " + invoiceId));
        return paymentRepository.findByOrganizationIdAndInvoiceIdOrderByPaymentDateAscIdAsc(organizationId, invoiceId)
            .stream().map(PaymentDto::from).toList();
    }

    @Transactional
    public PaymentDto recordAdditionalPayment(TenantPrincipal principal, CreatePaymentRequest req) {
        Invoice invoice = invoiceRepository.findByIdAndOrganizationId(req.invoiceId(), principal.organizationId())
            .orElseThrow(() -> new ResourceNotFoundException("Invoice not found: " + req.invoiceId()));

        Sale sale = saleRepository.findByIdAndOrganizationId(invoice.getSaleId(), principal.organizationId())
            .orElseThrow(() -> new ResourceNotFoundException("Sale not found: " + invoice.getSaleId()));

        BigDecimal amount = req.amount().setScale(2, RoundingMode.HALF_UP);
        if (amount.compareTo(BigDecimal.ZERO) <= 0) {
            throw new BusinessException("Payment amount must be positive");
        }
        if (invoice.getBalanceDue().compareTo(BigDecimal.ZERO) <= 0) {
            throw new BusinessException("Invoice " + invoice.getInvoiceNumber() + " is already fully paid");
        }
        if (amount.compareTo(invoice.getBalanceDue()) > 0) {
            throw new BusinessException("Payment amount (" + amount + ") cannot exceed balance due (" + invoice.getBalanceDue() + ")");
        }

        PaymentMethod method = PaymentMethod.fromString(req.paymentMethod());

        Payment payment = new Payment();
        payment.setOrganizationId(principal.organizationId());
        payment.setBranchId(principal.branchId());
        payment.setSaleId(sale.getId());
        payment.setInvoiceId(invoice.getId());
        payment.setCustomerId(invoice.getCustomerId());
        payment.setPaymentMethod(method.name());
        payment.setAmount(amount);
        payment.setReferenceNumber(req.referenceNumber() == null ? null : req.referenceNumber().trim());
        payment.setPaymentDate(Instant.now());
        payment.setNotes(req.notes());
        payment.setCreatedBy(principal.userId());
        Payment saved = paymentRepository.save(payment);

        BigDecimal newReceived = invoice.getAmountReceived().add(amount).setScale(2, RoundingMode.HALF_UP);
        BigDecimal newDue = invoice.getNetPayable().subtract(newReceived).setScale(2, RoundingMode.HALF_UP);
        String newStatus = resolveStatus(invoice.getNetPayable(), newReceived, newDue).name();

        invoice.setAmountReceived(newReceived);
        invoice.setBalanceDue(newDue);
        invoice.setPaymentStatus(newStatus);
        invoiceRepository.save(invoice);

        sale.setAmountReceived(newReceived);
        sale.setBalanceDue(newDue);
        sale.setPaymentStatus(newStatus);
        saleRepository.save(sale);

        if (invoice.getCustomerId() != null) {
            customerRepository.findByIdAndOrganizationIdAndActiveTrue(invoice.getCustomerId(), principal.organizationId())
                .ifPresent(c -> {
                    if (!c.isWalkIn()) {
                        c.setBalance(c.getBalance().subtract(amount).setScale(2, RoundingMode.HALF_UP));
                        c.setUpdatedAt(Instant.now());
                        customerRepository.save(c);
                    }
                });
        }

        return PaymentDto.from(saved);
    }

    public static PaymentStatus resolveStatus(BigDecimal netPayable, BigDecimal amountReceived, BigDecimal balanceDue) {
        if (netPayable.compareTo(BigDecimal.ZERO) <= 0 || balanceDue.compareTo(BigDecimal.ZERO) <= 0) {
            return PaymentStatus.PAID;
        }
        if (amountReceived.compareTo(BigDecimal.ZERO) > 0) {
            return PaymentStatus.PARTIALLY_PAID;
        }
        return PaymentStatus.UNPAID;
    }
}
