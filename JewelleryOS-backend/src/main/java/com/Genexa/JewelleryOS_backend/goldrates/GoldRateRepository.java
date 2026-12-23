package com.Genexa.JewelleryOS_backend.goldrates;

import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface GoldRateRepository extends JpaRepository<GoldRate, Long> {
    List<GoldRate> findByOrganizationIdOrderByEffectiveDateDescCreatedAtDesc(Long organizationId);
    List<GoldRate> findByOrganizationIdAndCurrentTrueOrderByTouchPerMilleDesc(Long organizationId);
    Optional<GoldRate> findByOrganizationIdAndPurityCodeIgnoreCaseAndCurrentTrue(Long organizationId, String purityCode);
}
