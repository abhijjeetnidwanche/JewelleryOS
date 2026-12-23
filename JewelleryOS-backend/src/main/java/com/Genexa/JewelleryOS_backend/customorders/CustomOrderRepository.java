package com.Genexa.JewelleryOS_backend.customorders;

import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface CustomOrderRepository extends JpaRepository<CustomOrder, Long> {

    List<CustomOrder> findByOrganizationIdAndBranchIdOrderByCreatedAtDescIdDesc(Long organizationId, Long branchId);

    Optional<CustomOrder> findByIdAndOrganizationIdAndBranchId(Long id, Long organizationId, Long branchId);

    Optional<CustomOrder> findByOrganizationIdAndIdempotencyKey(Long organizationId, String idempotencyKey);

    Optional<CustomOrder> findByOrganizationIdAndOrderSourceAndExternalOrderId(
        Long organizationId,
        OrderSource orderSource,
        String externalOrderId
    );
}
