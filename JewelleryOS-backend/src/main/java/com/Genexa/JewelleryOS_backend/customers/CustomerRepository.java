package com.Genexa.JewelleryOS_backend.customers;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface CustomerRepository extends JpaRepository<Customer, Long> {

    List<Customer> findByOrganizationIdAndActiveTrueOrderByWalkInDescNameAsc(Long organizationId);

    List<Customer> findByOrganizationIdAndActiveTrueAndWalkInFalseOrderByCreatedAtDescIdDesc(Long organizationId);

    Optional<Customer> findByIdAndOrganizationIdAndActiveTrue(Long id, Long organizationId);

    Optional<Customer> findFirstByOrganizationIdAndWalkInTrueAndActiveTrue(Long organizationId);

    Optional<Customer> findByOrganizationIdAndMobileAndActiveTrue(Long organizationId, String mobile);

    Optional<Customer> findFirstByOrganizationIdAndMobileIn(Long organizationId, Collection<String> mobiles);

    Optional<Customer> findByOrganizationIdAndExternalSourceAndExternalCustomerId(
        Long organizationId,
        String externalSource,
        String externalCustomerId
    );

    @Query("""
        SELECT c FROM Customer c
        WHERE c.organizationId = :orgId AND c.active = true
          AND (LOWER(c.name) LIKE LOWER(CONCAT('%', :q, '%'))
               OR COALESCE(c.mobile, '') LIKE CONCAT('%', :q, '%'))
        ORDER BY c.walkIn DESC, c.name ASC
        """)
    List<Customer> searchByNameOrMobile(@Param("orgId") Long organizationId, @Param("q") String query);
}
