package com.Genexa.JewelleryOS_backend.goldrates;

import com.Genexa.JewelleryOS_backend.common.ResourceNotFoundException;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class GoldRateService {

    private final GoldRateRepository goldRateRepository;

    public GoldRateService(GoldRateRepository goldRateRepository) {
        this.goldRateRepository = goldRateRepository;
    }

    @Transactional(readOnly = true)
    public List<GoldRateDto> listAll(Long organizationId) {
        return goldRateRepository.findByOrganizationIdOrderByEffectiveDateDescCreatedAtDesc(organizationId)
            .stream().map(GoldRateDto::from).toList();
    }

    @Transactional(readOnly = true)
    public List<GoldRateDto> listCurrent(Long organizationId) {
        return goldRateRepository.findByOrganizationIdAndCurrentTrueOrderByTouchPerMilleDesc(organizationId)
            .stream().map(GoldRateDto::from).toList();
    }

    @Transactional(readOnly = true)
    public Map<String, GoldRate> getCurrentRateMap(Long organizationId) {
        return goldRateRepository.findByOrganizationIdAndCurrentTrueOrderByTouchPerMilleDesc(organizationId)
            .stream()
            .collect(Collectors.toMap(r -> r.getPurityCode().toUpperCase(), Function.identity(), (a, b) -> a));
    }

    @Transactional(readOnly = true)
    public GoldRate requireCurrentRate(Long organizationId, String purityCode) {
        return goldRateRepository.findByOrganizationIdAndPurityCodeIgnoreCaseAndCurrentTrue(organizationId, purityCode)
            .orElseThrow(() -> new ResourceNotFoundException("Current gold rate not configured for purity: " + purityCode));
    }
}
