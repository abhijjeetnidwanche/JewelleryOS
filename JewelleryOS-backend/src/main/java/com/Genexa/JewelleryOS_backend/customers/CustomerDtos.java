package com.Genexa.JewelleryOS_backend.customers;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.Instant;

public final class CustomerDtos {
    private CustomerDtos() {}

    public record CustomerDto(
        Long id,
        String name,
        String mobile,
        String email,
        String address,
        String gstin,
        BigDecimal balance,
        BigDecimal totalSpent,
        boolean walkIn,
        CustomerSource customerSource,
        Instant createdAt,
        Instant updatedAt
    ) {
        public CustomerDto(
            Long id,
            String name,
            String mobile,
            String email,
            String address,
            String gstin,
            BigDecimal balance,
            BigDecimal totalSpent,
            boolean walkIn
        ) {
            this(id, name, mobile, email, address, gstin, balance, totalSpent, walkIn, CustomerSource.OFFLINE, null, null);
        }

        public static CustomerDto from(Customer c) {
            return new CustomerDto(
                c.getId(),
                c.getName(),
                c.getMobile(),
                c.getEmail(),
                c.getAddress(),
                c.getGstin(),
                c.getBalance(),
                c.getTotalSpent(),
                c.isWalkIn(),
                c.getCustomerSource() == null ? CustomerSource.OFFLINE : c.getCustomerSource(),
                c.getCreatedAt(),
                c.getUpdatedAt()
            );
        }
    }

    public record CreateCustomerRequest(
        @NotBlank(message = "Customer name is required")
        @Size(max = 150, message = "Customer name must be at most 150 characters")
        String name,

        @Pattern(regexp = "^$|^[0-9+\\-\\s()]{8,20}$", message = "Mobile number must be 8 to 15 digits")
        String mobile,

        @Email(message = "Invalid email format")
        @Size(max = 120)
        String email,

        @Size(max = 500)
        String address,

        @Pattern(regexp = "^$|^[0-9]{2}[A-Z]{5}[0-9]{4}[A-Z]{1}[1-9A-Z]{1}Z[0-9A-Z]{1}$",
            message = "GSTIN must be a valid 15-character GSTIN")
        String gstin
    ) {}

    public record FirquiOrderCustomerRequest(
        @NotBlank(message = "External order ID is required")
        @Size(max = 100, message = "External order ID must be at most 100 characters")
        String externalOrderId,

        @Size(max = 100, message = "External order number must be at most 100 characters")
        String externalOrderNumber,

        @Size(max = 100, message = "External customer ID must be at most 100 characters")
        String externalCustomerId,

        @NotBlank(message = "Customer name is required")
        @Size(max = 150, message = "Customer name must be at most 150 characters")
        String customerName,

        @NotBlank(message = "Mobile number is required")
        @Pattern(regexp = "^[0-9+\\-\\s()]{8,20}$", message = "Mobile number must be 8 to 15 digits")
        String mobile,

        @Email(message = "Invalid email format")
        @Size(max = 120)
        String email,

        @Size(max = 500)
        String address,

        @Size(max = 40)
        String orderStatus,

        @DecimalMin(value = "0.00", message = "Order total cannot be negative")
        BigDecimal orderTotal,

        Instant orderedAt
    ) {}

    public record FirquiOrderSyncResponse(
        CustomerDto customer,
        Long externalOrderLinkId,
        String externalOrderId,
        boolean reusedExistingCustomer,
        boolean orderAlreadyLinked
    ) {}
}
