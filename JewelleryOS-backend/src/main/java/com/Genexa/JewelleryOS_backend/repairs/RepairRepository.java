package com.Genexa.JewelleryOS_backend.repairs;

import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface RepairRepository extends JpaRepository<Repair, Long> {

    List<Repair> findByOrganizationIdAndBranchIdOrderByCreatedAtDescIdDesc(Long organizationId, Long branchId);

    Optional<Repair> findByIdAndOrganizationIdAndBranchId(Long id, Long organizationId, Long branchId);

    Optional<Repair> findByOrganizationIdAndIdempotencyKey(Long organizationId, String idempotencyKey);
}
