package com.Genexa.JewelleryOS_backend.exchanges;

import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface OldGoldExchangeRepository extends JpaRepository<OldGoldExchange, Long> {
    Optional<OldGoldExchange> findByIdAndOrganizationId(Long id, Long organizationId);
    Optional<OldGoldExchange> findBySaleIdAndOrganizationId(Long saleId, Long organizationId);
    List<OldGoldExchange> findByOrganizationIdOrderByCreatedAtDesc(Long organizationId);
}
