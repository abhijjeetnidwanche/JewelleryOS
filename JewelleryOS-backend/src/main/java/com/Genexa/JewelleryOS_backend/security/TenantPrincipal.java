package com.Genexa.JewelleryOS_backend.security;

import java.security.Principal;

public record TenantPrincipal(
    Long userId,
    String username,
    String fullName,
    Long organizationId,
    Long branchId,
    String role
) implements Principal {
    @Override
    public String getName() {
        return username;
    }
}
