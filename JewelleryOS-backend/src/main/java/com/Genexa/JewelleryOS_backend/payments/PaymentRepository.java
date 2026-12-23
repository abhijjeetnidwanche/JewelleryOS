package com.Genexa.JewelleryOS_backend.payments;

import java.time.Instant;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface PaymentRepository extends JpaRepository<Payment, Long> {
    List<Payment> findByOrganizationIdAndInvoiceIdOrderByPaymentDateAscIdAsc(Long organizationId, Long invoiceId);
    List<Payment> findByOrganizationIdAndSaleIdOrderByPaymentDateAscIdAsc(Long organizationId, Long saleId);

    @Query("""
        SELECT p.paymentMethod, COALESCE(SUM(p.amount), 0)
        FROM Payment p
        JOIN Sale s ON s.id = p.saleId
        WHERE p.organizationId = :orgId
          AND p.branchId = :branchId
          AND p.paymentDate >= :startInstant
          AND p.paymentDate < :endInstant
          AND UPPER(s.status) NOT IN ('CANCELLED', 'RETURNED')
        GROUP BY p.paymentMethod
        """)
    List<Object[]> sumPaymentsByMethodBetween(
        @Param("orgId") Long organizationId,
        @Param("branchId") Long branchId,
        @Param("startInstant") Instant startInstant,
        @Param("endInstant") Instant endInstant
    );
}
