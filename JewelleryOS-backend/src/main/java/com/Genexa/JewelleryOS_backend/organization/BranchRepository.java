package com.Genexa.JewelleryOS_backend.organization;

import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface BranchRepository extends JpaRepository<Branch, Long> {
    Optional<Branch> findByIdAndOrganizationIdAndActiveTrue(Long id, Long organizationId);
}
