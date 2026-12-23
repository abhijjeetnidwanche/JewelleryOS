package com.Genexa.JewelleryOS_backend.inventory;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface InventoryMovementRepository extends JpaRepository<InventoryMovement, Long> {
    List<InventoryMovement> findByOrganizationIdAndProductIdOrderByCreatedAtDesc(Long organizationId, Long productId);
}
