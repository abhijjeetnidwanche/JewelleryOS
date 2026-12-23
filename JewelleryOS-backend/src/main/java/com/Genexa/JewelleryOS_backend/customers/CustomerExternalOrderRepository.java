package com.Genexa.JewelleryOS_backend.customers;

import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface CustomerExternalOrderRepository extends JpaRepository<CustomerExternalOrder, Long> {

    Optional<CustomerExternalOrder> findByOrganizationIdAndExternalSourceAndExternalOrderId(
        Long organizationId,
        String externalSource,
        String externalOrderId
    );

    List<CustomerExternalOrder> findByOrganizationIdAndCustomerIdOrderByCreatedAtDesc(
        Long organizationId,
        Long customerId
    );
}
