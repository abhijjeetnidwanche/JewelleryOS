package com.Genexa.JewelleryOS_backend.sales;

import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface SaleRepository extends JpaRepository<Sale, Long> {
    List<Sale> findByOrganizationIdOrderBySaleDateDescIdDesc(Long organizationId);
    Optional<Sale> findByIdAndOrganizationId(Long id, Long organizationId);
    Optional<Sale> findByOrganizationIdAndIdempotencyKey(Long organizationId, String idempotencyKey);
}
