package com.Genexa.JewelleryOS_backend.products;

import jakarta.persistence.LockModeType;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ProductRepository extends JpaRepository<Product, Long> {

    List<Product> findByOrganizationIdAndBranchIdAndActiveTrueOrderBySkuAsc(Long organizationId, Long branchId);

    Optional<Product> findByIdAndOrganizationIdAndBranchIdAndActiveTrue(Long id, Long organizationId, Long branchId);

    Optional<Product> findByIdAndOrganizationIdAndActiveTrue(Long id, Long organizationId);

    Optional<Product> findByIdAndOrganizationId(Long id, Long organizationId);

    Optional<Product> findByIdAndOrganizationIdAndBranchId(Long id, Long organizationId, Long branchId);

    Optional<Product> findByOrganizationIdAndSkuIgnoreCase(Long organizationId, String sku);

    Optional<Product> findByOrganizationIdAndSkuIgnoreCaseAndActiveTrue(Long organizationId, String sku);

    List<Product> findByOrganizationIdAndFirquiSyncStatusIn(
        Long organizationId,
        Collection<FirquiSyncStatus> statuses
    );

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
        SELECT p FROM Product p
        WHERE p.organizationId = :orgId AND p.branchId = :branchId AND p.id = :id
        """)
    Optional<Product> findByIdAnyStateForUpdate(
        @Param("orgId") Long organizationId,
        @Param("branchId") Long branchId,
        @Param("id") Long id
    );

    @Query("""
        SELECT p FROM Product p
        WHERE p.organizationId = :orgId AND p.branchId = :branchId AND p.active = true
          AND (LOWER(p.sku) = LOWER(:code) OR LOWER(COALESCE(p.barcode, '')) = LOWER(:code))
        """)
    Optional<Product> findBySkuOrBarcode(@Param("orgId") Long organizationId, @Param("branchId") Long branchId, @Param("code") String code);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
        SELECT p FROM Product p
        WHERE p.organizationId = :orgId AND p.branchId = :branchId AND p.active = true
          AND (p.id = :id)
        """)
    Optional<Product> findByIdForUpdate(@Param("orgId") Long organizationId, @Param("branchId") Long branchId, @Param("id") Long id);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
        SELECT p FROM Product p
        WHERE p.organizationId = :orgId AND p.branchId = :branchId AND p.active = true
          AND LOWER(p.sku) = LOWER(:sku)
        """)
    Optional<Product> findBySkuForUpdate(@Param("orgId") Long organizationId, @Param("branchId") Long branchId, @Param("sku") String sku);

    @Query("""
        SELECT p FROM Product p
        WHERE p.organizationId = :orgId AND p.branchId = :branchId AND p.active = true
          AND (LOWER(p.sku) LIKE LOWER(CONCAT('%', :q, '%'))
               OR LOWER(COALESCE(p.barcode, '')) LIKE LOWER(CONCAT('%', :q, '%'))
               OR LOWER(p.name) LIKE LOWER(CONCAT('%', :q, '%'))
               OR LOWER(COALESCE(p.category, '')) LIKE LOWER(CONCAT('%', :q, '%')))
        ORDER BY p.sku ASC
        """)
    List<Product> search(@Param("orgId") Long organizationId, @Param("branchId") Long branchId, @Param("q") String query);
}
