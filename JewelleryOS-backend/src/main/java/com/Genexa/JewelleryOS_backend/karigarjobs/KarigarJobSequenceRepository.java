package com.Genexa.JewelleryOS_backend.karigarjobs;

import jakarta.persistence.LockModeType;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface KarigarJobSequenceRepository extends JpaRepository<KarigarJobSequence, Long> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT ks FROM KarigarJobSequence ks WHERE ks.organizationId = :orgId")
    Optional<KarigarJobSequence> findByOrganizationIdForUpdate(@Param("orgId") Long organizationId);
}
