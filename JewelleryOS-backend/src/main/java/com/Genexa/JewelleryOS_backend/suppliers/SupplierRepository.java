package com.Genexa.JewelleryOS_backend.suppliers;

import jakarta.persistence.LockModeType;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface SupplierRepository extends JpaRepository<Supplier, Long> {

    List<Supplier> findByOrganizationIdAndActiveTrueOrderByCreatedAtDescIdDesc(Long organizationId);

    List<Supplier> findByOrganizationIdAndActiveTrueOrderByBalanceDueDescNameAsc(Long organizationId);

    Optional<Supplier> findByIdAndOrganizationIdAndActiveTrue(Long id, Long organizationId);

    Optional<Supplier> findByOrganizationIdAndIdempotencyKey(Long organizationId, String idempotencyKey);

    Optional<Supplier> findByOrganizationIdAndNameIgnoreCaseAndActiveTrue(Long organizationId, String name);

    Optional<Supplier> findFirstByOrganizationIdAndPhoneInAndActiveTrue(Long organizationId, Collection<String> phones);

    Optional<Supplier> findByOrganizationIdAndGstinIgnoreCaseAndActiveTrue(Long organizationId, String gstin);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
        SELECT s FROM Supplier s
        WHERE s.organizationId = :orgId AND s.id = :id AND s.active = true
        """)
    Optional<Supplier> findByIdForUpdate(@Param("orgId") Long organizationId, @Param("id") Long id);
}
