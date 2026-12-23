package com.Genexa.JewelleryOS_backend.payments;

import com.Genexa.JewelleryOS_backend.payments.PaymentDtos.CreatePaymentRequest;
import com.Genexa.JewelleryOS_backend.payments.PaymentDtos.PaymentDto;
import com.Genexa.JewelleryOS_backend.security.AuthService;
import com.Genexa.JewelleryOS_backend.security.TenantPrincipal;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/payments")
public class PaymentController {

    private final PaymentService paymentService;

    public PaymentController(PaymentService paymentService) {
        this.paymentService = paymentService;
    }

    @GetMapping("/invoice/{invoiceId}")
    public List<PaymentDto> listByInvoice(@PathVariable Long invoiceId) {
        TenantPrincipal principal = AuthService.requirePrincipal();
        return paymentService.listByInvoice(principal.organizationId(), invoiceId);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public PaymentDto createPayment(@Valid @RequestBody CreatePaymentRequest request) {
        TenantPrincipal principal = AuthService.requirePrincipal();
        return paymentService.recordAdditionalPayment(principal, request);
    }
}
