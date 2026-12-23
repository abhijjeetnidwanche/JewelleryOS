package com.Genexa.JewelleryOS_backend.exchanges;

import com.Genexa.JewelleryOS_backend.common.ResourceNotFoundException;
import com.Genexa.JewelleryOS_backend.customers.CustomerService;
import com.Genexa.JewelleryOS_backend.exchanges.ExchangeDtos.OldGoldExchangeDto;
import com.Genexa.JewelleryOS_backend.exchanges.ExchangeDtos.OldGoldExchangeRequest;
import com.Genexa.JewelleryOS_backend.goldrates.GoldRate;
import com.Genexa.JewelleryOS_backend.goldrates.GoldRateService;
import com.Genexa.JewelleryOS_backend.sales.BillingCalculationService;
import com.Genexa.JewelleryOS_backend.sales.BillingCalculationService.OldGoldCalculation;
import com.Genexa.JewelleryOS_backend.security.TenantPrincipal;
import java.math.BigDecimal;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class OldGoldExchangeService {

    private final OldGoldExchangeRepository exchangeRepository;
    private final GoldRateService goldRateService;
    private final CustomerService customerService;
    private final BillingCalculationService calculationService;

    public OldGoldExchangeService(
        OldGoldExchangeRepository exchangeRepository,
        GoldRateService goldRateService,
        CustomerService customerService,
        BillingCalculationService calculationService
    ) {
        this.exchangeRepository = exchangeRepository;
        this.goldRateService = goldRateService;
        this.customerService = customerService;
        this.calculationService = calculationService;
    }

    @Transactional
    public OldGoldExchange createExchangeRecord(
        TenantPrincipal principal,
        OldGoldExchangeRequest req,
        Long customerId,
        Long saleId,
        Long invoiceId
    ) {
        if (customerId != null) {
            customerService.requireCustomer(principal.organizationId(), customerId);
        }
        GoldRate rate24K = goldRateService.requireCurrentRate(principal.organizationId(), "24K");
        BigDecimal stoneWt = req.stoneWeight() == null ? BigDecimal.ZERO : req.stoneWeight();
        BigDecimal dedPct = req.deductionPercent() == null ? BigDecimal.ZERO : req.deductionPercent();

        OldGoldCalculation calc = calculationService.calculateOldGold(
            req.grossWeight(),
            stoneWt,
            req.purityTouch(),
            dedPct,
            rate24K.getRatePerGram()
        );

        OldGoldExchange ex = new OldGoldExchange();
        ex.setOrganizationId(principal.organizationId());
        ex.setBranchId(principal.branchId());
        ex.setSaleId(saleId);
        ex.setInvoiceId(invoiceId);
        ex.setCustomerId(customerId);
        ex.setGrossWeight(calc.grossWeight());
        ex.setStoneWeight(calc.stoneWeight());
        ex.setNetGoldWeight(calc.netGoldWeight());
        ex.setPurityTouch(calc.purityTouch());
        ex.setPurityLabel(req.purityLabel() != null && !req.purityLabel().isBlank()
            ? req.purityLabel().trim()
            : calc.purityTouch() + " Touch");
        ex.setTestingResult(req.testingResult() != null && !req.testingResult().isBlank()
            ? req.testingResult().trim()
            : "XRF / Touchstone Verified");
        ex.setFineWeight(calc.fineWeight());
        ex.setApplicableGoldRate(calc.applicableGoldRate());
        ex.setGrossExchangeValue(calc.grossExchangeValue());
        ex.setDeductionPercent(calc.deductionPercent());
        ex.setDeductionAmount(calc.deductionAmount());
        ex.setFinalExchangeAmount(calc.finalExchangeAmount());
        ex.setNotes(req.notes());
        ex.setCreatedBy(principal.userId());

        return exchangeRepository.save(ex);
    }

    @Transactional
    public OldGoldExchangeDto createStandalone(TenantPrincipal principal, OldGoldExchangeRequest req) {
        OldGoldExchange saved = createExchangeRecord(principal, req, req.customerId(), null, null);
        return OldGoldExchangeDto.from(saved);
    }

    @Transactional(readOnly = true)
    public OldGoldExchangeDto getById(Long organizationId, Long id) {
        OldGoldExchange ex = exchangeRepository.findByIdAndOrganizationId(id, organizationId)
            .orElseThrow(() -> new ResourceNotFoundException("Old gold exchange not found: " + id));
        return OldGoldExchangeDto.from(ex);
    }

    @Transactional(readOnly = true)
    public List<OldGoldExchangeDto> listAll(Long organizationId) {
        return exchangeRepository.findByOrganizationIdOrderByCreatedAtDesc(organizationId)
            .stream().map(OldGoldExchangeDto::from).toList();
    }
}
