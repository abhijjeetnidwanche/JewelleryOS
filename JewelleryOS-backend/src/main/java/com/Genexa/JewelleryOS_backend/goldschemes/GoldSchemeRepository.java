package com.Genexa.JewelleryOS_backend.goldschemes;

import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface GoldSchemeRepository extends JpaRepository<GoldScheme, Long> {

    List<GoldScheme> findByOrganizationIdAndBranchIdOrderByCreatedAtDescIdDesc(Long organizationId, Long branchId);

    Optional<GoldScheme> findByIdAndOrganizationIdAndBranchId(Long id, Long organizationId, Long branchId);

    Optional<GoldScheme> findByOrganizationIdAndIdempotencyKey(Long organizationId, String idempotencyKey);
}
