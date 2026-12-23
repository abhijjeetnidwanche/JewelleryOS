package com.Genexa.JewelleryOS_backend;

import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.Genexa.JewelleryOS_backend.security.JwtService;
import com.Genexa.JewelleryOS_backend.security.TenantPrincipal;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

@SpringBootTest
@ActiveProfiles("prod")
class ApiSecurityWebMvcTest {

    @Autowired private WebApplicationContext context;
    @Autowired private JwtService jwtService;

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders
            .webAppContextSetup(context)
            .apply(springSecurity())
            .build();
    }

    @Test
    void unauthenticatedRequestsToProtectedApisReturn401WhilePublicEndpointsRemainAccessible() throws Exception {
        mockMvc.perform(get("/api/health"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.status").value("UP"));

        mockMvc.perform(post("/api/auth/login")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"username\":\"admin\",\"password\":\"Admin@123\"}"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.token").isNotEmpty());

        mockMvc.perform(get("/api/customers"))
            .andExpect(status().isUnauthorized())
            .andExpect(jsonPath("$.code").value("UNAUTHORIZED"));

        mockMvc.perform(get("/api/suppliers"))
            .andExpect(status().isUnauthorized())
            .andExpect(jsonPath("$.code").value("UNAUTHORIZED"));

        mockMvc.perform(get("/api/purchases"))
            .andExpect(status().isUnauthorized())
            .andExpect(jsonPath("$.code").value("UNAUTHORIZED"));

        mockMvc.perform(get("/api/products"))
            .andExpect(status().isUnauthorized())
            .andExpect(jsonPath("$.code").value("UNAUTHORIZED"));
    }

    @Test
    void expiredAndMalformedTokensReturn401AndValidJwtAllowsAccessWithTenantIsolation() throws Exception {
        JwtService expiredIssuer = new JwtService(
            "JewelleryOS-Dev-Secret-Key-Change-In-Production-At-Least-64-Bytes-Long-2026",
            -1000L
        );
        String expiredToken = expiredIssuer.generateToken(
            new TenantPrincipal(1L, "admin", "Showroom Admin", 1L, 1L, "ADMIN")
        );

        mockMvc.perform(get("/api/customers")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + expiredToken))
            .andExpect(status().isUnauthorized())
            .andExpect(jsonPath("$.code").value("TOKEN_EXPIRED"));

        mockMvc.perform(get("/api/suppliers")
                .header(HttpHeaders.AUTHORIZATION, "Bearer not-a-valid-jwt"))
            .andExpect(status().isUnauthorized())
            .andExpect(jsonPath("$.code").value("INVALID_TOKEN"));

        String validOrg1Token = jwtService.generateToken(
            new TenantPrincipal(1L, "admin", "Showroom Admin", 1L, 1L, "ADMIN")
        );
        mockMvc.perform(get("/api/auth/me")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + validOrg1Token))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.username").value("admin"))
            .andExpect(jsonPath("$.organizationId").value(1));

        mockMvc.perform(get("/api/customers")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + validOrg1Token))
            .andExpect(status().isOk());

        mockMvc.perform(post("/api/sales")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + validOrg1Token)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"items\":[],\"discountPercent\":150}"))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));
    }
}
