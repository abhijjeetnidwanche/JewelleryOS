package com.Genexa.JewelleryOS_backend.customers;

import com.Genexa.JewelleryOS_backend.common.BusinessException;
import com.Genexa.JewelleryOS_backend.customers.CustomerDtos.FirquiOrderCustomerRequest;
import com.Genexa.JewelleryOS_backend.customers.CustomerDtos.FirquiOrderSyncResponse;
import jakarta.validation.Valid;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.HexFormat;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/customers/integrations/firqui")
public class FirquiIntegrationController {

    private final OnlineCustomerSyncService onlineCustomerSyncService;
    private final boolean enabled;
    private final String apiKey;
    private final String webhookSecret;
    private final Long organizationId;
    private final Long branchId;

    public FirquiIntegrationController(
        OnlineCustomerSyncService onlineCustomerSyncService,
        @Value("${app.integrations.firqui.enabled:true}") boolean enabled,
        @Value("${app.integrations.firqui.api-key:}") String apiKey,
        @Value("${app.integrations.firqui.webhook-secret:}") String webhookSecret,
        @Value("${app.integrations.firqui.organization-id:1}") Long organizationId,
        @Value("${app.integrations.firqui.branch-id:1}") Long branchId
    ) {
        this.onlineCustomerSyncService = onlineCustomerSyncService;
        this.enabled = enabled;
        this.apiKey = apiKey == null ? "" : apiKey.trim();
        this.webhookSecret = webhookSecret == null ? "" : webhookSecret.trim();
        this.organizationId = organizationId;
        this.branchId = branchId;
    }

    @PostMapping("/orders")
    @ResponseStatus(HttpStatus.OK)
    public FirquiOrderSyncResponse syncOrderCustomer(
        @RequestHeader(name = "X-Firqui-Api-Key", required = false) String providedKey,
        @RequestHeader(name = "X-Firqui-Signature", required = false) String providedSignature,
        @Valid @RequestBody FirquiOrderCustomerRequest request
    ) {
        if (!enabled) {
            throw new BusinessException(HttpStatus.SERVICE_UNAVAILABLE, "FIRQUI_INTEGRATION_DISABLED",
                "Firqui Jewels integration is currently disabled.");
        }
        verifyApiKey(providedKey);
        verifyOptionalSignature(providedSignature, request);
        return onlineCustomerSyncService.syncOnlineOrderCustomer(organizationId, branchId, request);
    }

    private void verifyApiKey(String providedKey) {
        if (apiKey.isEmpty() || providedKey == null || providedKey.isBlank()) {
            throw new BusinessException(HttpStatus.UNAUTHORIZED, "INVALID_INTEGRATION_AUTH",
                "Missing or invalid Firqui integration credentials.");
        }
        boolean matched = MessageDigest.isEqual(
            apiKey.getBytes(StandardCharsets.UTF_8),
            providedKey.trim().getBytes(StandardCharsets.UTF_8)
        );
        if (!matched) {
            throw new BusinessException(HttpStatus.UNAUTHORIZED, "INVALID_INTEGRATION_AUTH",
                "Missing or invalid Firqui integration credentials.");
        }
    }

    private void verifyOptionalSignature(String providedSignature, FirquiOrderCustomerRequest request) {
        if (webhookSecret.isEmpty()) {
            return;
        }
        if (providedSignature == null || providedSignature.isBlank()) {
            throw new BusinessException(HttpStatus.UNAUTHORIZED, "INVALID_INTEGRATION_SIGNATURE",
                "Missing Firqui webhook signature.");
        }
        String canonical = String.join("|",
            safe(request.externalOrderId()),
            safe(request.externalCustomerId()),
            safe(request.mobile()),
            safe(request.customerName())
        );
        String expectedHex = hmacSha256Hex(webhookSecret, canonical);
        String normalized = providedSignature.trim();
        if (normalized.startsWith("sha256=")) {
            normalized = normalized.substring(7);
        }
        boolean matched = MessageDigest.isEqual(
            expectedHex.getBytes(StandardCharsets.UTF_8),
            normalized.toLowerCase().getBytes(StandardCharsets.UTF_8)
        );
        if (!matched) {
            throw new BusinessException(HttpStatus.UNAUTHORIZED, "INVALID_INTEGRATION_SIGNATURE",
                "Invalid Firqui webhook signature.");
        }
    }

    private static String hmacSha256Hex(String secret, String payload) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            byte[] digest = mac.doFinal(payload.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (Exception ex) {
            throw new IllegalStateException("Failed to compute HMAC signature", ex);
        }
    }

    private static String safe(String s) {
        return s == null ? "" : s.trim();
    }
}
