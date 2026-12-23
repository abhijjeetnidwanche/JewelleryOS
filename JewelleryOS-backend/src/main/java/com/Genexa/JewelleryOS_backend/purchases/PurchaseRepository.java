package com.Genexa.JewelleryOS_backend.purchases;

import com.Genexa.JewelleryOS_backend.purchases.PurchaseDtos.PurchaseDto;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface PurchaseRepository extends JpaRepository<Purchase, Long> {

    Optional<Purchase> findByOrganizationIdAndIdempotencyKey(Long organizationId, String idempotencyKey);

    @Query("""
        SELECT new com.Genexa.JewelleryOS_backend.purchases.PurchaseDtos$PurchaseDto(
            p.id,
            p.supplierId,
            s.name,
            p.productId,
            pr.sku,
            pr.name,
            p.quantity,
            p.costPerItem,
            p.totalAmount,
            p.paidAmount,
            p.balanceAmount,
            p.supplierBillNumber,
            p.purchaseDate,
            p.createdAt
        )
        FROM Purchase p
        JOIN Supplier s ON s.id = p.supplierId
        JOIN Product pr ON pr.id = p.productId
        WHERE p.organizationId = :orgId AND p.branchId = :branchId
        ORDER BY p.purchaseDate DESC, p.id DESC
        """)
    List<PurchaseDto> findHistoryByOrganizationAndBranch(
        @Param("orgId") Long organizationId,
        @Param("branchId") Long branchId
    );

    @Query("""
        SELECT new com.Genexa.JewelleryOS_backend.purchases.PurchaseDtos$PurchaseDto(
            p.id,
            p.supplierId,
            s.name,
            p.productId,
            pr.sku,
            pr.name,
            p.quantity,
            p.costPerItem,
            p.totalAmount,
            p.paidAmount,
            p.balanceAmount,
            p.supplierBillNumber,
            p.purchaseDate,
            p.createdAt
        )
        FROM Purchase p
        JOIN Supplier s ON s.id = p.supplierId
        JOIN Product pr ON pr.id = p.productId
        WHERE p.id = :id AND p.organizationId = :orgId AND p.branchId = :branchId
        """)
    Optional<PurchaseDto> findDtoById(
        @Param("id") Long id,
        @Param("orgId") Long organizationId,
        @Param("branchId") Long branchId
    );
}
