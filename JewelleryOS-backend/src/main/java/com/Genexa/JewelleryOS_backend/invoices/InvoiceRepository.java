package com.Genexa.JewelleryOS_backend.invoices;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface InvoiceRepository extends JpaRepository<Invoice, Long> {
    Optional<Invoice> findByIdAndOrganizationId(Long id, Long organizationId);
    Optional<Invoice> findByOrganizationIdAndInvoiceNumberIgnoreCase(Long organizationId, String invoiceNumber);
    Optional<Invoice> findBySaleIdAndOrganizationId(Long saleId, Long organizationId);
    List<Invoice> findByOrganizationIdOrderByIssuedAtDescIdDesc(Long organizationId);

    @Query("""
        SELECT i.issuedAt, i.invoiceTotal
        FROM Invoice i
        JOIN Sale s ON s.id = i.saleId
        WHERE i.organizationId = :orgId
          AND i.branchId = :branchId
          AND i.issuedAt >= :startInstant
          AND i.issuedAt < :endInstant
          AND UPPER(s.status) NOT IN ('CANCELLED', 'RETURNED')
        ORDER BY i.issuedAt DESC
        """)
    List<Object[]> findInvoiceAmountsInWindow(
        @Param("orgId") Long organizationId,
        @Param("branchId") Long branchId,
        @Param("startInstant") Instant startInstant,
        @Param("endInstant") Instant endInstant
    );

    @Query("""
        SELECT i.customerId, COALESCE(SUM(i.invoiceTotal), 0), COALESCE(SUM(i.balanceDue), 0)
        FROM Invoice i
        JOIN Sale s ON s.id = i.saleId
        WHERE i.organizationId = :orgId
          AND i.branchId = :branchId
          AND i.customerId IS NOT NULL
          AND UPPER(s.status) NOT IN ('CANCELLED', 'RETURNED')
        GROUP BY i.customerId
        """)
    List<Object[]> sumCustomerTotalsAndBalances(
        @Param("orgId") Long organizationId,
        @Param("branchId") Long branchId
    );
}
