package com.Genexa.JewelleryOS_backend.products;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ProductImageRepository extends JpaRepository<ProductImage, Long> {

    List<ProductImage> findByOrganizationIdAndProductIdOrderBySortOrderAsc(Long organizationId, Long productId);

    List<ProductImage> findByOrganizationIdAndProductIdInOrderByProductIdAscSortOrderAsc(
        Long organizationId,
        Collection<Long> productIds
    );

    Optional<ProductImage> findByIdAndOrganizationId(Long id, Long organizationId);

    Optional<ProductImage> findByIdAndOrganizationIdAndProductId(Long id, Long organizationId, Long productId);

    Optional<ProductImage> findByProductIdAndSortOrder(Long productId, Integer sortOrder);

    Optional<ProductImage> findByProductIdAndSha256Checksum(Long productId, String sha256Checksum);

    boolean existsByProductIdAndImageRole(Long productId, ProductImageRole imageRole);

    @Query("SELECT COALESCE(MAX(pi.sortOrder), -1) FROM ProductImage pi WHERE pi.productId = :productId")
    int findMaxSortOrderByProductId(@Param("productId") Long productId);
}
