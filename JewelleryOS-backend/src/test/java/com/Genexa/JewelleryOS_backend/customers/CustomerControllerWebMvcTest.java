package com.Genexa.JewelleryOS_backend.customers;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.Genexa.JewelleryOS_backend.common.BusinessException;
import com.Genexa.JewelleryOS_backend.common.GlobalExceptionHandler;
import com.Genexa.JewelleryOS_backend.customers.CustomerDtos.CustomerDto;
import com.Genexa.JewelleryOS_backend.customers.CustomerDtos.FirquiOrderSyncResponse;
import com.Genexa.JewelleryOS_backend.security.TenantPrincipal;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.HexFormat;
import java.util.List;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

class CustomerControllerWebMvcTest {

    private MockMvc mockMvc;
    private CustomerService customerService;
    private OnlineCustomerSyncService onlineCustomerSyncService;

    @BeforeEach
    void setUp() {
        SecurityContextHolder.getContext().setAuthentication(
            new UsernamePasswordAuthenticationToken(
                new TenantPrincipal(1L, "admin", "Showroom Admin", 1L, 1L, "ADMIN"),
                null,
                List.of(new SimpleGrantedAuthority("ROLE_ADMIN"))
            )
        );
        customerService = mock(CustomerService.class);
        onlineCustomerSyncService = mock(OnlineCustomerSyncService.class);
        CustomerController customerController = new CustomerController(customerService);
        FirquiIntegrationController firquiController = new FirquiIntegrationController(
            onlineCustomerSyncService, true, "test-firqui-key", "test-hmac-secret", 1L, 1L
        );

        mockMvc = MockMvcBuilders
            .standaloneSetup(customerController, firquiController)
            .setControllerAdvice(new GlobalExceptionHandler())
            .build();
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void listsNamedCustomersExcludingWalkInWhenRequested() throws Exception {
        when(customerService.listNamedCustomers(1L)).thenReturn(List.of(
            new CustomerDto(2L, "Aarav Sharma", "9820112233", null, null, null,
                BigDecimal.ZERO, BigDecimal.ZERO, false, CustomerSource.OFFLINE, Instant.now(), Instant.now())
        ));

        mockMvc.perform(get("/api/customers?includeWalkIn=false"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$[0].name").value("Aarav Sharma"))
            .andExpect(jsonPath("$[0].mobile").value("9820112233"))
            .andExpect(jsonPath("$[0].customerSource").value("OFFLINE"));
    }

    @Test
    void returnsConflictWhenDuplicateMobileIsSubmitted() throws Exception {
        when(customerService.create(any(), any())).thenThrow(
            new BusinessException(HttpStatus.CONFLICT, "DUPLICATE_MOBILE",
                "A customer with mobile number 9820112233 already exists.")
        );

        mockMvc.perform(post("/api/customers")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"name\":\"Aarav Duplicate\",\"mobile\":\"9820112233\"}"))
            .andExpect(status().isConflict())
            .andExpect(jsonPath("$.code").value("DUPLICATE_MOBILE"));
    }

    @Test
    void rejectsFirquiOrderSyncWithoutValidApiKeyOrSignature() throws Exception {
        String body = "{\"externalOrderId\":\"FQ-1001\",\"externalCustomerId\":\"FC-10\",\"customerName\":\"Riya Verma\",\"mobile\":\"9876543210\"}";

        mockMvc.perform(post("/api/customers/integrations/firqui/orders")
                .contentType(MediaType.APPLICATION_JSON)
                .content(body))
            .andExpect(status().isUnauthorized())
            .andExpect(jsonPath("$.code").value("INVALID_INTEGRATION_AUTH"));

        mockMvc.perform(post("/api/customers/integrations/firqui/orders")
                .header("X-Firqui-Api-Key", "test-firqui-key")
                .header("X-Firqui-Signature", "sha256=deadbeef")
                .contentType(MediaType.APPLICATION_JSON)
                .content(body))
            .andExpect(status().isUnauthorized())
            .andExpect(jsonPath("$.code").value("INVALID_INTEGRATION_SIGNATURE"));
    }

    @Test
    void acceptsValidFirquiOrderSyncWithApiKeyAndHmacSignature() throws Exception {
        String canonical = "FQ-1001|FC-10|9876543210|Riya Verma";
        String sig = "sha256=" + hmac("test-hmac-secret", canonical);

        CustomerDto dto = new CustomerDto(
            10L, "Riya Verma", "9876543210", null, null, null,
            BigDecimal.ZERO, BigDecimal.ZERO, false, CustomerSource.ONLINE, Instant.now(), Instant.now()
        );
        when(onlineCustomerSyncService.syncOnlineOrderCustomer(eq(1L), eq(1L), any()))
            .thenReturn(new FirquiOrderSyncResponse(dto, 55L, "FQ-1001", false, false));

        String body = "{\"externalOrderId\":\"FQ-1001\",\"externalCustomerId\":\"FC-10\",\"customerName\":\"Riya Verma\",\"mobile\":\"9876543210\"}";
        mockMvc.perform(post("/api/customers/integrations/firqui/orders")
                .header("X-Firqui-Api-Key", "test-firqui-key")
                .header("X-Firqui-Signature", sig)
                .contentType(MediaType.APPLICATION_JSON)
                .content(body))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.customer.name").value("Riya Verma"))
            .andExpect(jsonPath("$.customer.customerSource").value("ONLINE"))
            .andExpect(jsonPath("$.externalOrderId").value("FQ-1001"));
    }

    private static String hmac(String secret, String payload) throws Exception {
        Mac mac = Mac.getInstance("HmacSHA256");
        mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
        return HexFormat.of().formatHex(mac.doFinal(payload.getBytes(StandardCharsets.UTF_8)));
    }
}
