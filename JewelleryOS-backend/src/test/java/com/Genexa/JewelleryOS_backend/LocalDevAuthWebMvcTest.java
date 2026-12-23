package com.Genexa.JewelleryOS_backend;

import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

@SpringBootTest
@ActiveProfiles("local-dev")
class LocalDevAuthWebMvcTest {

    @Autowired private WebApplicationContext context;

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders
            .webAppContextSetup(context)
            .apply(springSecurity())
            .build();
    }

    @Test
    void allowsLoopbackRequestsWithoutTokenAndRejectsRemoteRequests() throws Exception {
        mockMvc.perform(get("/api/auth/me")
                .with(req -> {
                    req.setRemoteAddr("127.0.0.1");
                    return req;
                }))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.username").value("admin"))
            .andExpect(jsonPath("$.organizationId").value(1));

        mockMvc.perform(get("/api/customers")
                .with(req -> {
                    req.setRemoteAddr("127.0.0.1");
                    return req;
                }))
            .andExpect(status().isOk());

        mockMvc.perform(get("/api/suppliers")
                .with(req -> {
                    req.setRemoteAddr("127.0.0.1");
                    return req;
                }))
            .andExpect(status().isOk());

        mockMvc.perform(get("/api/purchases")
                .with(req -> {
                    req.setRemoteAddr("127.0.0.1");
                    return req;
                }))
            .andExpect(status().isOk());

        // Stale/expired token on loopback still succeeds in local-dev bypass
        mockMvc.perform(get("/api/products")
                .header(HttpHeaders.AUTHORIZATION, "Bearer invalid.stale.token")
                .with(req -> {
                    req.setRemoteAddr("127.0.0.1");
                    return req;
                }))
            .andExpect(status().isOk());

        // Non-loopback remote requests remain blocked even in local-dev
        mockMvc.perform(get("/api/customers")
                .with(req -> {
                    req.setRemoteAddr("203.0.113.10");
                    return req;
                }))
            .andExpect(status().isUnauthorized())
            .andExpect(jsonPath("$.code").value("UNAUTHORIZED"));
    }
}
