package com.Genexa.JewelleryOS_backend.security;

import jakarta.validation.constraints.NotBlank;
import java.math.BigDecimal;

public final class AuthDtos {
    private AuthDtos() {}

    public record LoginRequest(
        @NotBlank(message = "Username is required") String username,
        @NotBlank(message = "Password is required") String password
    ) {}

    public record OrganizationSummary(
        Long id,
        String name,
        String legalName,
        String gstin,
        String phone,
        String email,
        String address,
        String branchName,
        BigDecimal gstRatePct
    ) {}

    public record UserInfo(
        Long id,
        String username,
        String fullName,
        String role,
        Long organizationId,
        Long branchId,
        OrganizationSummary organization
    ) {}

    public record AuthResponse(
        String token,
        String tokenType,
        UserInfo user
    ) {}
}
