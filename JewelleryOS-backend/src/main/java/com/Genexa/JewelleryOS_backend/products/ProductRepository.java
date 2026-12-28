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

    List<Product> findByOrganizationIdAndBranchIdOrderBySkuAsc(Long organizationId, Long branchId);

    List<Product> findByOrganizationIdAndBranchIdAndStatusOrderBySkuAsc(
        Long organizationId,
        Long branchId,
        ProductStatus status
    );

    Optional<Product> findByIdAndOrganizationIdAndBranchIdAndActiveTrue(Long id, Long organizationId, Long branchId);

    Optional<Product> findByIdAndOrganizationIdAndActiveTrue(Long id, Long organizationId);

    Optional<Product> findByIdAndOrganizationId(Long id, Long organizationId);

    Optional<Product> findByIdAndOrganizationIdAndBranchId(Long id, Long organizationId, Long branchId);

    Optional<Product> findByOrganizationIdAndSkuIgnoreCase(Long organizationId, String sku);

    Optional<Product> findByOrganizationIdAndSkuIgnoreCaseAndActiveTrue(Long organizationId, String sku);

    boolean existsByOrganizationIdAndSkuIgnoreCase(Long organizationId, String sku);

    @Query("SELECT p.sku FROM Product p WHERE p.organizationId = :orgId")
    List<String> findAllSkusByOrganizationId(@Param("orgId") Long organizationId);

    @Query("""
        SELECT DISTINCT p.category FROM Product p
        WHERE p.organizationId = :orgId AND p.category IS NOT NULL AND TRIM(p.category) <> ''
        ORDER BY p.category ASC
        """)
    List<String> findDistinctCategories(@Param("orgId") Long organizationId);

    @Query("""
        SELECT DISTINCT p.collection FROM Product p
        WHERE p.organizationId = :orgId AND p.collection IS NOT NULL AND TRIM(p.collection) <> ''
        ORDER BY p.collection ASC
        """)
    List<String> findDistinctCollections(@Param("orgId") Long organizationId);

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
               OR LOWER(COALESCE(p.category, '')) LIKE LOWER(CONCAT('%', :q, '%'))
               OR LOWER(COALESCE(p.collection, '')) LIKE LOWER(CONCAT('%', :q, '%'))
               OR LOWER(COALESCE(p.tags, '')) LIKE LOWER(CONCAT('%', :q, '%')))
        ORDER BY p.sku ASC
        """)
    List<Product> search(@Param("orgId") Long organizationId, @Param("branchId") Long branchId, @Param("q") String query);

    @Query("""
        SELECT p FROM Product p
        WHERE p.organizationId = :orgId AND p.branchId = :branchId
          AND (:status IS NULL OR p.status = :status)
          AND (:q = ''
               OR LOWER(p.sku) LIKE LOWER(CONCAT('%', :q, '%'))
               OR LOWER(COALESCE(p.barcode, '')) LIKE LOWER(CONCAT('%', :q, '%'))
               OR LOWER(p.name) LIKE LOWER(CONCAT('%', :q, '%'))
               OR LOWER(COALESCE(p.category, '')) LIKE LOWER(CONCAT('%', :q, '%'))
               OR LOWER(COALESCE(p.collection, '')) LIKE LOWER(CONCAT('%', :q, '%'))
               OR LOWER(COALESCE(p.tags, '')) LIKE LOWER(CONCAT('%', :q, '%')))
        ORDER BY p.sku ASC
        """)
    List<Product> searchAnyState(
        @Param("orgId") Long organizationId,
        @Param("branchId") Long branchId,
        @Param("status") ProductStatus status,
        @Param("q") String query
    );
}
