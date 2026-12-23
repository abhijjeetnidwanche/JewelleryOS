package com.Genexa.JewelleryOS_backend.invoices;

import com.Genexa.JewelleryOS_backend.common.ResourceNotFoundException;
import com.Genexa.JewelleryOS_backend.exchanges.ExchangeDtos.OldGoldExchangeDto;
import com.Genexa.JewelleryOS_backend.exchanges.OldGoldExchangeRepository;
import com.Genexa.JewelleryOS_backend.invoices.InvoiceDtos.InvoiceDto;
import com.Genexa.JewelleryOS_backend.invoices.InvoiceDtos.InvoiceItemDto;
import com.Genexa.JewelleryOS_backend.payments.PaymentDtos.PaymentDto;
import com.Genexa.JewelleryOS_backend.payments.PaymentRepository;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class InvoiceService {

    private final InvoiceRepository invoiceRepository;
    private final PaymentRepository paymentRepository;
    private final OldGoldExchangeRepository exchangeRepository;

    public InvoiceService(
        InvoiceRepository invoiceRepository,
        PaymentRepository paymentRepository,
        OldGoldExchangeRepository exchangeRepository
    ) {
        this.invoiceRepository = invoiceRepository;
        this.paymentRepository = paymentRepository;
        this.exchangeRepository = exchangeRepository;
    }

    @Transactional(readOnly = true)
    public List<InvoiceDto> listAll(Long organizationId) {
        return invoiceRepository.findByOrganizationIdOrderByIssuedAtDescIdDesc(organizationId)
            .stream()
            .map(inv -> toDto(inv, organizationId))
            .toList();
    }

    @Transactional(readOnly = true)
    public InvoiceDto getById(Long organizationId, Long invoiceId) {
        Invoice invoice = invoiceRepository.findByIdAndOrganizationId(invoiceId, organizationId)
            .orElseThrow(() -> new ResourceNotFoundException("Invoice not found: " + invoiceId));
        return toDto(invoice, organizationId);
    }

    @Transactional(readOnly = true)
    public InvoiceDto getByNumber(Long organizationId, String invoiceNumber) {
        Invoice invoice = invoiceRepository.findByOrganizationIdAndInvoiceNumberIgnoreCase(organizationId, invoiceNumber.trim())
            .orElseThrow(() -> new ResourceNotFoundException("Invoice not found: " + invoiceNumber));
        return toDto(invoice, organizationId);
    }

    @Transactional(readOnly = true)
    public InvoiceDto toDto(Invoice inv, Long organizationId) {
        List<InvoiceItemDto> items = inv.getItems().stream().map(InvoiceItemDto::from).toList();
        List<PaymentDto> payments = paymentRepository
            .findByOrganizationIdAndInvoiceIdOrderByPaymentDateAscIdAsc(organizationId, inv.getId())
            .stream()
            .map(PaymentDto::from)
            .toList();
        OldGoldExchangeDto oldGold = exchangeRepository
            .findBySaleIdAndOrganizationId(inv.getSaleId(), organizationId)
            .map(OldGoldExchangeDto::from)
            .orElse(null);

        return new InvoiceDto(
            inv.getId(),
            inv.getSaleId(),
            inv.getCustomerId(),
            inv.getInvoiceNumber(),
            inv.getIssuedAt(),
            inv.getBusinessName(),
            inv.getBusinessGstin(),
            inv.getBusinessAddress(),
            inv.getBusinessPhone(),
            inv.getBusinessEmail(),
            inv.getBusinessLogoUrl(),
            inv.getBranchName(),
            inv.getBranchAddress(),
            inv.getCustomerName(),
            inv.getCustomerMobile(),
            inv.getCustomerAddress(),
            inv.getCustomerGstin(),
            inv.getSubtotal(),
            inv.getDiscountPercent(),
            inv.getDiscountAmount(),
            inv.getOldGoldAmount(),
            inv.getTaxableAmount(),
            inv.getCgstAmount(),
            inv.getSgstAmount(),
            inv.getIgstAmount(),
            inv.getGstAmount(),
            inv.getAdditionalCharges(),
            inv.getRoundOff(),
            inv.getInvoiceTotal(),
            inv.getNetPayable(),
            inv.getAmountReceived(),
            inv.getBalanceDue(),
            inv.getPaymentStatus(),
            inv.getAmountInWords(),
            inv.getTermsAndConditions(),
            items,
            payments,
            oldGold
        );
    }
}
