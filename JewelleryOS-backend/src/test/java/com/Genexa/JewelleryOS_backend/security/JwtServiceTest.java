package com.Genexa.JewelleryOS_backend.security;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

class JwtServiceTest {

    @Test
    void generatesAndParsesTenantClaims() {
        JwtService jwt = new JwtService("Test-Secret-Key-With-Enough-Bytes-For-HMAC-SHA256-Algorithm-2026", 3600000);
        TenantPrincipal input = new TenantPrincipal(10L, "admin", "Showroom Admin", 1L, 1L, "ADMIN");
        String token = jwt.generateToken(input);
        TenantPrincipal parsed = jwt.parseToken(token);

        assertEquals(10L, parsed.userId());
        assertEquals("admin", parsed.username());
        assertEquals("Showroom Admin", parsed.fullName());
        assertEquals(1L, parsed.organizationId());
        assertEquals(1L, parsed.branchId());
        assertEquals("ADMIN", parsed.role());
    }
}
