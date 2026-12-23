package com.Genexa.JewelleryOS_backend.goldschemes;

import jakarta.persistence.LockModeType;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface GoldSchemeSequenceRepository extends JpaRepository<GoldSchemeSequence, Long> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT gs FROM GoldSchemeSequence gs WHERE gs.organizationId = :orgId")
    Optional<GoldSchemeSequence> findByOrganizationIdForUpdate(@Param("orgId") Long organizationId);
}
