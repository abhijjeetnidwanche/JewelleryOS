package com.Genexa.JewelleryOS_backend.purchases;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.Genexa.JewelleryOS_backend.common.BusinessException;
import com.Genexa.JewelleryOS_backend.common.GlobalExceptionHandler;
import com.Genexa.JewelleryOS_backend.purchases.PurchaseDtos.PurchaseDto;
import com.Genexa.JewelleryOS_backend.security.TenantPrincipal;
import com.Genexa.JewelleryOS_backend.suppliers.SupplierController;
import com.Genexa.JewelleryOS_backend.suppliers.SupplierDtos.SupplierDto;
import com.Genexa.JewelleryOS_backend.suppliers.SupplierService;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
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

class SupplierPurchaseControllerWebMvcTest {

    private MockMvc supplierMvc;
    private MockMvc purchaseMvc;
    private SupplierService supplierService;
    private PurchaseService purchaseService;

    @BeforeEach
    void setUp() {
        SecurityContextHolder.getContext().setAuthentication(
            new UsernamePasswordAuthenticationToken(
                new TenantPrincipal(1L, "admin", "Showroom Admin", 1L, 1L, "ADMIN"),
                null,
                List.of(new SimpleGrantedAuthority("ROLE_ADMIN"))
            )
        );
        supplierService = mock(SupplierService.class);
        purchaseService = mock(PurchaseService.class);

        supplierMvc = MockMvcBuilders
            .standaloneSetup(new SupplierController(supplierService))
            .setControllerAdvice(new GlobalExceptionHandler())
            .build();

        purchaseMvc = MockMvcBuilders
            .standaloneSetup(new PurchaseController(purchaseService))
            .setControllerAdvice(new GlobalExceptionHandler())
            .build();
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void listsAndCreatesSuppliersWithValidationAndConflictHandling() throws Exception {
        SupplierDto dto = new SupplierDto(
            1L, "Zaveri Bullion", "9820012345", "27AABCM1234F1Z5",
            new BigDecimal("15000.00"), Instant.now(), Instant.now()
        );
        when(supplierService.listSuppliers(1L)).thenReturn(List.of(dto));
        when(supplierService.create(any(), any(), eq("sup-key-1"))).thenReturn(dto);

        supplierMvc.perform(get("/api/suppliers"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$[0].name").value("Zaveri Bullion"))
            .andExpect(jsonPath("$[0].balanceDue").value(15000.00));

        supplierMvc.perform(post("/api/suppliers")
                .header("Idempotency-Key", "sup-key-1")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"name\":\"Zaveri Bullion\",\"phone\":\"9820012345\",\"gstin\":\"27AABCM1234F1Z5\"}"))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.name").value("Zaveri Bullion"));

        verify(supplierService).create(any(), any(), eq("sup-key-1"));

        supplierMvc.perform(post("/api/suppliers")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"name\":\"   \"}"))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));

        when(supplierService.create(any(), any(), eq(null)))
            .thenThrow(new BusinessException(HttpStatus.CONFLICT, "DUPLICATE_SUPPLIER", "Duplicate supplier"));

        supplierMvc.perform(post("/api/suppliers")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"name\":\"Zaveri Bullion\"}"))
            .andExpect(status().isConflict())
            .andExpect(jsonPath("$.code").value("DUPLICATE_SUPPLIER"));
    }

    @Test
    void listsAndCreatesPurchasesWithIdempotencyHeaderAndValidation() throws Exception {
        PurchaseDto dto = new PurchaseDto(
            10L, 1L, "Zaveri Bullion", 2L, "BG-002", "Plain bangle",
            3, new BigDecimal("85000.00"), new BigDecimal("255000.00"),
            new BigDecimal("100000.00"), new BigDecimal("155000.00"),
            "BILL-901", Instant.now(), Instant.now()
        );
        when(purchaseService.listPurchases(any())).thenReturn(List.of(dto));
        when(purchaseService.createPurchase(any(), any(), eq("pur-key-1"))).thenReturn(dto);

        purchaseMvc.perform(get("/api/purchases"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$[0].supplierName").value("Zaveri Bullion"))
            .andExpect(jsonPath("$[0].productSku").value("BG-002"))
            .andExpect(jsonPath("$[0].balanceAmount").value(155000.00));

        purchaseMvc.perform(post("/api/purchases")
                .header("Idempotency-Key", "pur-key-1")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"supplierId\":1,\"productId\":2,\"quantity\":3,\"costPerItem\":85000.00,\"paidAmount\":100000.00,\"supplierBillNumber\":\"BILL-901\"}"))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.totalAmount").value(255000.00))
            .andExpect(jsonPath("$.balanceAmount").value(155000.00));

        verify(purchaseService).createPurchase(any(), any(), eq("pur-key-1"));

        purchaseMvc.perform(post("/api/purchases")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"supplierId\":1,\"productId\":2,\"quantity\":0,\"costPerItem\":100}"))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));
    }
}
