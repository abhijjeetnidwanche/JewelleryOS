package com.Genexa.JewelleryOS_backend.customorders;

import jakarta.persistence.LockModeType;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface CustomOrderSequenceRepository extends JpaRepository<CustomOrderSequence, Long> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT cs FROM CustomOrderSequence cs WHERE cs.organizationId = :orgId")
    Optional<CustomOrderSequence> findByOrganizationIdForUpdate(@Param("orgId") Long organizationId);
}
