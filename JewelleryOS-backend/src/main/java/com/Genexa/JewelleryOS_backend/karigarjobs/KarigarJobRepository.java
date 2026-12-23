package com.Genexa.JewelleryOS_backend.karigarjobs;

import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface KarigarJobRepository extends JpaRepository<KarigarJob, Long> {

    List<KarigarJob> findByOrganizationIdAndBranchIdOrderByCreatedAtDescIdDesc(Long organizationId, Long branchId);

    Optional<KarigarJob> findByIdAndOrganizationIdAndBranchId(Long id, Long organizationId, Long branchId);

    Optional<KarigarJob> findByOrganizationIdAndIdempotencyKey(Long organizationId, String idempotencyKey);
}
