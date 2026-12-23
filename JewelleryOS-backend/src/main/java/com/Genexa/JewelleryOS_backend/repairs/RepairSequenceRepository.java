package com.Genexa.JewelleryOS_backend.repairs;

import jakarta.persistence.LockModeType;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface RepairSequenceRepository extends JpaRepository<RepairSequence, Long> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT rs FROM RepairSequence rs WHERE rs.organizationId = :orgId")
    Optional<RepairSequence> findByOrganizationIdForUpdate(@Param("orgId") Long organizationId);
}
