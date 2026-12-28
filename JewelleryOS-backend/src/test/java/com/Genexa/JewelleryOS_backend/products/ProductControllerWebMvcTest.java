package com.Genexa.JewelleryOS_backend.products;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.Genexa.JewelleryOS_backend.common.BusinessException;
import com.Genexa.JewelleryOS_backend.common.GlobalExceptionHandler;
import com.Genexa.JewelleryOS_backend.products.ProductManagementDtos.CatalogOptionsDto;
import com.Genexa.JewelleryOS_backend.products.ProductManagementDtos.ProductImageDto;
import com.Genexa.JewelleryOS_backend.products.ProductManagementDtos.ProductManagementDto;
import com.Genexa.JewelleryOS_backend.products.ProductManagementDtos.RemoveProductResponse;
import com.Genexa.JewelleryOS_backend.products.ProductManagementDtos.SkuValidationResponse;
import com.Genexa.JewelleryOS_backend.security.TenantPrincipal;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

class ProductControllerWebMvcTest {

    private MockMvc mockMvc;
    private ProductService productService;
    private FirquiProductSyncService firquiSyncService;

    @BeforeEach
    void setUp() {
        SecurityContextHolder.getContext().setAuthentication(
            new UsernamePasswordAuthenticationToken(
                new TenantPrincipal(1L, "admin", "Showroom Admin", 1L, 1L, "ADMIN"),
                null,
                List.of(new SimpleGrantedAuthority("ROLE_ADMIN"))
            )
        );
        productService = mock(ProductService.class);
        firquiSyncService = mock(FirquiProductSyncService.class);
        ProductController controller = new ProductController(productService, firquiSyncService);

        mockMvc = MockMvcBuilders
            .standaloneSetup(controller)
            .setControllerAdvice(new GlobalExceptionHandler())
            .build();
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void listsProductsAndRejectsDuplicateSku() throws Exception {
        ProductManagementDto dto = sampleDto(10L, "JW-010", FirquiSyncStatus.SYNCED);
        when(productService.listProducts(any(), eq(""))).thenReturn(List.of(dto));

        mockMvc.perform(get("/api/products"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$[0].sku").value("JW-010"))
            .andExpect(jsonPath("$[0].firquiSyncStatus").value("SYNCED"));

        when(productService.createProduct(any(), any())).thenThrow(
            new BusinessException(HttpStatus.CONFLICT, "DUPLICATE_SKU", "SKU JW-010 already exists.")
        );

        String validBody = """
            {"sku":"JW-010","name":"Gold Ring","category":"Ring","purityCode":"22K",
             "grossWeight":5.0,"stoneWeight":0.5,"stoneCharges":1000,"makingChargePerGram":500,
             "wastagePercent":2.5,"costPrice":35000,"availableQty":2,"reorderLevel":1}
            """;
        mockMvc.perform(post("/api/products")
                .contentType(MediaType.APPLICATION_JSON)
                .content(validBody))
            .andExpect(status().isConflict())
            .andExpect(jsonPath("$.code").value("DUPLICATE_SKU"));
    }

    @Test
    void uploadsAndDeletesImagesAndTriggersFirquiSync() throws Exception {
        MockMultipartFile file = new MockMultipartFile("file", "ring.png", "image/png", new byte[] {1, 2, 3, 4});
        ProductImageDto imgDto = new ProductImageDto(
            99L, ProductImageRole.MAIN, 0, "/api/products/images/99?v=1", "ring.png", "image/png", 4L, Instant.now(), Instant.now()
        );
        when(productService.uploadImage(any(), eq(10L), eq(ProductImageRole.MAIN), eq(0), any())).thenReturn(imgDto);

        mockMvc.perform(multipart("/api/products/10/images")
                .file(file)
                .param("role", "MAIN")
                .param("slot", "0"))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.role").value("MAIN"))
            .andExpect(jsonPath("$.sortOrder").value(0));

        verify(firquiSyncService).trySync(1L, 10L);

        mockMvc.perform(delete("/api/products/10/images/99"))
            .andExpect(status().isNoContent());

        verify(productService).deleteImage(any(), eq(10L), eq(99L));
    }

    @Test
    void updatesProductAndRetriesFirquiSync() throws Exception {
        ProductManagementDto updated = sampleDto(10L, "JW-010", FirquiSyncStatus.SYNCED);
        when(productService.updateProduct(any(), eq(10L), any())).thenReturn(updated);
        when(productService.getProduct(any(), eq(10L))).thenReturn(updated);
        when(productService.getProductAnyState(any(), eq(10L))).thenReturn(updated);

        String body = """
            {"sku":"JW-010","name":"Updated Ring","category":"Ring","purityCode":"22K",
             "grossWeight":5.5,"stoneWeight":0.5,"stoneCharges":1200,"makingChargePerGram":520,
             "wastagePercent":2.5,"costPrice":37000,"availableQty":3,"reorderLevel":1}
            """;

        mockMvc.perform(put("/api/products/10")
                .contentType(MediaType.APPLICATION_JSON)
                .content(body))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.sku").value("JW-010"));

        mockMvc.perform(post("/api/products/10/sync-firqui"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.firquiSyncStatus").value("SYNCED"));
    }

    @Test
    void removesProductTriggersFirquiRemovalAndRejectsDuplicateRemoval() throws Exception {
        RemoveProductResponse pendingResp = new RemoveProductResponse(
            10L, "JW-010", "Gold Ring", true, Instant.now(),
            FirquiSyncStatus.PENDING_REMOVAL, "FQ-10", null, true
        );
        RemoveProductResponse removedResp = new RemoveProductResponse(
            10L, "JW-010", "Gold Ring", true, Instant.now(),
            FirquiSyncStatus.REMOVED, "FQ-10", null, true
        );
        when(productService.removeProduct(any(), eq(10L))).thenReturn(pendingResp);
        when(productService.getRemovalStatus(any(), eq(10L))).thenReturn(removedResp);

        mockMvc.perform(delete("/api/products/10"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.archived").value(true))
            .andExpect(jsonPath("$.firquiSyncStatus").value("REMOVED"))
            .andExpect(jsonPath("$.historicalRecordsPreserved").value(true));

        verify(firquiSyncService).trySyncRemoval(1L, 10L);

        when(productService.removeProduct(any(), eq(10L))).thenThrow(
            new BusinessException(HttpStatus.CONFLICT, "PRODUCT_ALREADY_REMOVED", "Product JW-010 has already been removed.")
        );

        mockMvc.perform(delete("/api/products/10"))
            .andExpect(status().isConflict())
            .andExpect(jsonPath("$.code").value("PRODUCT_ALREADY_REMOVED"));
    }

    @Test
    void supportsSkuGenerationValidationCatalogOptionsStatusReorderAndPermanentDelete() throws Exception {
        when(productService.generateNextSku(any())).thenReturn("JW-008");
        when(productService.validateSku(any(), eq("JW-008"), eq(null)))
            .thenReturn(new SkuValidationResponse("JW-008", true, true, "SKU JW-008 is valid and available."));
        when(productService.getCatalogOptions(any()))
            .thenReturn(new CatalogOptionsDto(List.of("Earrings", "Rings"), List.of("Pearls Gone Rogue")));

        mockMvc.perform(get("/api/products/next-sku"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.sku").value("JW-008"));

        mockMvc.perform(get("/api/products/validate-sku").param("sku", "JW-008"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.valid").value(true))
            .andExpect(jsonPath("$.available").value(true));

        mockMvc.perform(get("/api/products/catalog-options"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.categories[0]").value("Earrings"))
            .andExpect(jsonPath("$.collections[0]").value("Pearls Gone Rogue"));

        ProductManagementDto published = sampleDto(10L, "JW-008", FirquiSyncStatus.PENDING);
        when(productService.changeStatus(any(), eq(10L), eq(ProductStatus.PUBLISHED))).thenReturn(published);
        when(productService.getProduct(any(), eq(10L))).thenReturn(published);

        mockMvc.perform(patch("/api/products/10/status")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"status\":\"PUBLISHED\"}"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.sku").value("JW-008"));
        verify(firquiSyncService).trySync(1L, 10L);

        when(productService.reorderMedia(any(), eq(10L), eq(List.of(20L, 19L)))).thenReturn(published);
        mockMvc.perform(put("/api/products/10/media/reorder")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"mediaIds\":[20,19]}"))
            .andExpect(status().isOk());

        when(productService.deleteProductPermanently(any(), eq(10L)))
            .thenReturn(Map.of("deleted", true, "id", 10L, "sku", "JW-008"));
        mockMvc.perform(delete("/api/products/10/permanent"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.deleted").value(true))
            .andExpect(jsonPath("$.sku").value("JW-008"));
    }

    private static ProductManagementDto sampleDto(Long id, String sku, FirquiSyncStatus status) {
        return new ProductManagementDto(
            id, sku, "Gold Ring", "Ring", "GOLD", "22K",
            new BigDecimal("5.000"), new BigDecimal("0.500"), new BigDecimal("4.500"),
            new BigDecimal("1000.00"), new BigDecimal("500.00"), new BigDecimal("2.50"),
            new BigDecimal("35000.00"), 2, 1, new BigDecimal("7000.00"), new BigDecimal("36500.00"),
            null, List.of(), "FQ-10", status, Instant.now(), null, 1, Instant.now(), Instant.now()
        );
    }
}
